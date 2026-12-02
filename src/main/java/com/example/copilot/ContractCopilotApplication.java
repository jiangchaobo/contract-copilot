package com.example.copilot;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;

/**
 * ERP 采购合同智能助手启动类
 *
 * 能力：
 *  1. RAG：合同条款问答（带来源引用）
 *  2. Tool Calling：智能审核（供应商/价格/审批链）
 *  3. MCP：把 ERP 能力暴露给外部 Agent
 */
@SpringBootApplication
public class ContractCopilotApplication {

    public static void main(String[] args) {
        SpringApplication.run(ContractCopilotApplication.class, args);
    }

    /** 全局 ChatClient，统一入口，便于加公共 Advisor */
    @Bean
    ChatClient chatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem("""
                        你是某跨境电商 ERP 的采购合同助手。
                        职责：基于提供的合同条款回答问题、辅助审核采购单、排查对账差异。
                        规则：
                        1. 回答合同条款问题时，必须基于检索到的文档内容，不要编造；
                        2. 涉及金额、供应商、审批链时，优先调用工具获取真实数据；
                        3. 回答简洁、专业，给出可追溯的依据。
                        """)
                .build();
    }
}
