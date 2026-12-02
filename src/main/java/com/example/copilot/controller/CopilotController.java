package com.example.copilot.controller;

import com.example.copilot.rag.ContractRagService;
import com.example.copilot.service.ContractAuditService;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.Map;

/**
 * REST API：PHP 存量系统通过这些接口调用 Java AI 服务
 *
 * 集成方式（PHP 侧）：
 *   $client = new GuzzleHttp\Client();
 *   $res = $client->post('http://java-ai-service:8080/api/audit', ['json' => [...]]);
 */
@RestController
@RequestMapping("/api")
public class CopilotController {

    private final ContractRagService ragService;
    private final ContractAuditService auditService;

    public CopilotController(ContractRagService ragService, ContractAuditService auditService) {
        this.ragService = ragService;
        this.auditService = auditService;
    }

    /**
     * 1. 合同条款问答
     * POST /api/rag/ask  {"question":"付款方式是什么？","contractNo":"HT2026001"}
     */
    @PostMapping("/rag/ask")
    public Map<String, String> ask(@RequestBody Map<String, String> req) {
        String answer = ragService.ask(req.get("question"), req.get("contractNo"));
        return Map.of("answer", answer);
    }

    /**
     * 2. 合同 PDF 入库
     * POST /api/rag/ingest  (multipart: file + contractNo)
     */
    @PostMapping("/rag/ingest")
    public Map<String, Object> ingest(@RequestParam("file") MultipartFile file,
                                      @RequestParam("contractNo") String contractNo) {
        Resource resource = file.getResource();
        int chunks = ragService.ingestContract(resource, contractNo);
        return Map.of("contractNo", contractNo, "chunks", chunks, "message", "入库成功");
    }

    /**
     * 3. 采购单智能审核
     * POST /api/audit  {"supplierCode":"SUP001","sku":"SKU1001",...}
     */
    @PostMapping("/audit")
    public Map<String, String> audit(@RequestBody AuditRequest req) {
        String result = auditService.audit(
                req.supplierCode(), req.sku(), req.unitPrice(),
                req.totalAmount(), req.poNo());
        return Map.of("result", result);
    }

    /**
     * 4. 对账差异问答
     * POST /api/reconcile/ask  {"poNo":"PO20260002","question":"差异原因是什么？"}
     */
    @PostMapping("/reconcile/ask")
    public Map<String, String> reconcile(@RequestBody Map<String, String> req) {
        String answer = auditService.askReconciliation(req.get("poNo"), req.get("question"));
        return Map.of("answer", answer);
    }

    /** 健康检查（PHP 侧探活） */
    @GetMapping("/health")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP", "service", "contract-copilot"));
    }

    public record AuditRequest(String supplierCode, String sku, BigDecimal unitPrice,
                               BigDecimal totalAmount, String poNo) {}
}
