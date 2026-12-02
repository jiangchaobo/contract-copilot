package com.example.copilot.service;

import com.example.copilot.tool.ProcurementTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/**
 * 智能审核服务：ChatClient + @Tool 自动编排
 *
 * 大模型会自主决定调用哪些工具（供应商校验 / 审批链 / 价格校验 / 对账），
 * 然后基于工具返回的真实数据给出审核结论 —— 这正是 Tool Calling 的价值。
 */
@Service
public class ContractAuditService {

    private final ChatClient chatClient;
    private final ProcurementTools tools;

    public ContractAuditService(ChatClient chatClient, ProcurementTools tools) {
        this.chatClient = chatClient;
        this.tools = tools;
    }

    /**
     * 采购单智能审核
     */
    public String audit(String supplierCode, String sku, BigDecimal unitPrice,
                        BigDecimal totalAmount, String poNo) {
        String userPrompt = """
                请对以下采购单做合规审核，逐项检查并给出结论：
                - 供应商编码：%s
                - SKU：%s
                - 采购单价：%s 元
                - 采购总金额：%s 元
                - 采购单号：%s

                要求：
                1. 调用 checkSupplier 校验供应商资质；
                2. 调用 validatePrice 校验单价是否超标；
                3. 调用 checkApprovalChain 确定所需审批级别；
                4. 调用 reconcileOrder 检查三单是否一致；
                5. 汇总各项结果，给出"通过/不通过/需人工复核"的最终结论和理由。
                """.formatted(supplierCode, sku, unitPrice, totalAmount, poNo);

        return chatClient.prompt()
                .user(userPrompt)
                .tools(tools)          // 把所有 @Tool 暴露给大模型
                .call()
                .content();
    }

    /**
     * 对账差异问答：让大模型基于对账工具结果回答
     */
    public String askReconciliation(String poNo, String question) {
        return chatClient.prompt()
                .user("采购单号：" + poNo + "\n问题：" + question)
                .tools(tools)
                .call()
                .content();
    }
}
