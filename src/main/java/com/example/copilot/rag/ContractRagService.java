package com.example.copilot.rag;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.document.Document;
import org.springframework.ai.reader.pdf.PagePdfDocumentReader;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * RAG 服务：合同入库 + 带来源引用的问答
 *
 * 流程：PDF 合同 -> 分页读取 -> 切分 -> 向量化 -> Redis -> 检索增强问答
 */
@Service
public class ContractRagService {

    private final ChatModel chatModel;
    private final VectorStore vectorStore;

    @Value("${copilot.rag.top-k:5}")
    private int topK;

    @Value("${copilot.rag.similarity-threshold:0.6}")
    private double similarityThreshold;

    public ContractRagService(ChatModel chatModel, VectorStore vectorStore) {
        this.chatModel = chatModel;
        this.vectorStore = vectorStore;
    }

    /**
     * 合同 PDF 入库：读取 -> 按 Token 切分 -> 向量化存入 Redis
     *
     * @param pdf contract PDF 资源
     * @param contractNo 合同编号（作为 metadata，便于过滤与溯源）
     * @return 入库的切片数量
     */
    public int ingestContract(Resource pdf, String contractNo) {
        // 1. 分页读取 PDF
        List<Document> pages = new PagePdfDocumentReader(pdf).get();

        // 2. 按 Token 切分（保留 overlap，避免条款被切断）
        TokenTextSplitter splitter = TokenTextSplitter.builder()
                .build();
        List<Document> chunks = splitter.apply(pages);

        // 3. 补充 metadata：合同编号 + 来源
        chunks.forEach(doc -> doc.getMetadata().putAll(Map.of(
                "contractNo", contractNo,
                "source", pdf.getFilename() != null ? pdf.getFilename() : contractNo
        )));

        // 4. 写入向量库（自动调用 EmbeddingModel 向量化）
        vectorStore.add(chunks);
        return chunks.size();
    }

    /**
     * 合同条款问答：检索相关条款 -> 拼入上下文 -> LLM 生成带依据的回答
     *
     * @param question 用户问题
     * @param contractNo 限定合同编号（可为空，为空则全库检索）
     */
    public String ask(String question, String contractNo) {
        // 1. 构造检索请求（可按合同编号过滤）
        SearchRequest.Builder searchBuilder = SearchRequest.builder()
                .query(question)
                .topK(topK)
                .similarityThreshold(similarityThreshold);
        if (contractNo != null && !contractNo.isBlank()) {
            searchBuilder.filterExpression("contractNo == '" + contractNo + "'");
        }

        // 2. 检索相似条款
        List<Document> hits = vectorStore.similaritySearch(searchBuilder.build());
        if (hits == null || hits.isEmpty()) {
            return "未找到相关合同条款，请确认合同是否已入库或换个问法。";
        }

        // 3. 拼上下文（带来源，便于溯源）
        StringBuilder context = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            Document d = hits.get(i);
            context.append("【条款").append(i + 1).append("｜来源:")
                   .append(d.getMetadata().getOrDefault("source", "未知"))
                   .append("】\n")
                   .append(d.getText())
                   .append("\n\n");
        }

        // 4. 交给 LLM 生成（这里手写 RAG，便于理解；也可换成 RetrievalAugmentationAdvisor）
        return ChatClient.create(chatModel)
                .prompt()
                .system("""
                        你是采购合同助手。严格基于下面提供的合同条款回答用户问题，
                        不要编造合同中没有的内容。回答末尾请列出你参考的条款编号。
                        如果条款不足以回答，明确说明"合同中未找到相关约定"。

                        合同条款如下：
                        """ + context)
                .user(question)
                .call()
                .content();
    }
}
