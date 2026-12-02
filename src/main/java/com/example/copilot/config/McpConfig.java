package com.example.copilot.config;

import com.example.copilot.tool.ProcurementTools;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MCP Server 配置：把采购域工具暴露给外部 Agent（如 Claude Desktop、Cursor、其他 AI 系统）
 *
 * 暴露后，外部 Agent 可通过 MCP 协议调用：
 *  - checkSupplier      供应商资质校验
 *  - validatePrice      单价校验
 *  - checkApprovalChain 审批链判定
 *  - reconcileOrder     跨系统对账
 *
 * 对应 application.yml 中的 spring.ai.mcp.server 配置。
 */
@Configuration
public class McpConfig {

    @Bean
    public ToolCallbackProvider procurementTools(ProcurementTools tools) {
        return MethodToolCallbackProvider.builder()
                .toolObjects(tools)
                .build();
    }
}
