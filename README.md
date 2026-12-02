# ERP 采购合同智能助手（Contract Copilot）

基于 **Spring AI 2.0 GA + Spring Boot 4.1 + Java 17+** 的可运行骨架，演示如何把大模型工程化接入 ERP 采购业务。

## 三大能力

| 能力 | 实现 | 对应代码 |
|---|---|---|
| **RAG 合同问答** | PDF 合同 → 切片 → 向量化 → Redis → 带来源引用问答 | `rag/ContractRagService.java` |
| **Tool Calling 智能审核** | `@Tool` 暴露供应商/价格/审批/对账工具，大模型自主编排调用 | `tool/ProcurementTools.java`、`service/ContractAuditService.java` |
| **MCP Server** | 把采购能力暴露给外部 Agent（Claude/Cursor 等） | `config/McpConfig.java` |

## 版本基线（2026-06 官方）

- Spring AI **2.0.0 GA**（支持 Spring Boot 4.0.x / 4.1.x）
- Spring Boot **4.1.0**
- Java **17+**（推荐 21，可用虚拟线程）
- 依赖：OpenAI 兼容模型 / Redis 向量库 / MCP Server / Actuator

## 快速启动

### 1. 环境准备
```bash
# Redis（需带 RediSearch 模块，Redis Stack）
docker run -d -p 6379:6379 redis/redis-stack:latest

# 配置模型 Key
export DEEPSEEK_API_KEY=sk-你的key
```

### 2. 修改配置
`src/main/resources/application.yml` 中：
- `spring.ai.openai.base-url` / `api-key` / `chat.options.model`：换成你的模型厂商
- `spring.ai.openai.embedding.options.model`：换成该厂商支持的 embedding 模型

> 换通义：`base-url: https://dashscope.aliyuncs.com/compatible-mode/v1`，`model: qwen-plus`
> 换智谱：`base-url: https://open.bigmodel.cn/api/paas/v4`，`model: glm-4`

### 3. 启动
```bash
mvn spring-boot:run
# 或打包后运行
mvn package -DskipTests
java -jar target/contract-copilot-1.0.0.jar
```

## API 示例（PHP 侧集成）

```bash
# 1. 合同入库
curl -F file=@合同.pdf -F contractNo=HT2026001 http://localhost:8080/api/rag/ingest

# 2. 合同条款问答
curl -X POST http://localhost:8080/api/rag/ask \
  -H 'Content-Type: application/json' \
  -d '{"question":"付款方式是什么？","contractNo":"HT2026001"}'

# 3. 采购单智能审核
curl -X POST http://localhost:8080/api/audit \
  -H 'Content-Type: application/json' \
  -d '{"supplierCode":"SUP001","sku":"SKU1001","unitPrice":13.5,"totalAmount":60000,"poNo":"PO20260001"}'

# 4. 对账差异问答
curl -X POST http://localhost:8080/api/reconcile/ask \
  -H 'Content-Type: application/json' \
  -d '{"poNo":"PO20260002","question":"为什么入库数量不对？"}'
```

PHP 调用示例：
```php
$client = new \GuzzleHttp\Client();
$res = $client->post('http://java-ai-service:8080/api/audit', [
    'json' => [
        'supplierCode' => 'SUP001',
        'sku' => 'SKU1001',
        'unitPrice' => 13.5,
        'totalAmount' => 60000,
        'poNo' => 'PO20260001',
    ],
]);
$result = json_decode($res->getBody(), true)['result'];
```

## 接入真实 ERP（改造点）

`ProcurementTools.java` 里的方法是 Mock 数据，接真实系统时只需替换方法体：

| 工具方法 | 替换为 |
|---|---|
| `checkSupplier()` | 查 `supplier` 表 |
| `validatePrice()` | 查 `price_history` 表 |
| `checkApprovalChain()` | 读审批规则配置表 |
| `reconcileOrder()` | 查 `purchase_order` / `receipt` / `payable` 三表比对 |

注解和签名不用动，大模型调用方式不变。

## 目录结构

```
src/main/java/com/example/copilot/
├── ContractCopilotApplication.java   # 启动类 + 全局 ChatClient
├── config/McpConfig.java             # MCP Server 工具暴露
├── rag/ContractRagService.java       # RAG 入库 + 问答
├── tool/ProcurementTools.java        # @Tool 采购域工具集
├── service/ContractAuditService.java # Tool Calling 审核编排
├── controller/CopilotController.java # REST API（PHP 集成入口）
└── model/                            # DTO 放这里
```

## 要点

- Spring AI 2.0 的 ChatClient / @Tool / MCP / RAG Advisor
- 多轮对话、会话隔离、结构化输出
- 大模型接入的工程化问题：限流、超时、可观测（Actuator + Micrometer）
- Java 21 虚拟线程、JDK 17+ 新特性
- 与存量 PHP 系统平滑集成（REST / MQ）
