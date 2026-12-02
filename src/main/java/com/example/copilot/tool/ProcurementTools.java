package com.example.copilot.tool;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 采购域工具集：通过 @Tool 暴露给大模型，实现 Tool Calling 智能审核与对账。
 *
 * 这里是示例实现（Mock 数据）。接入真实 ERP 时，把方法体换成
 * 调用你的 MySQL / Redis / 内部 API 即可，注解和签名不用动。
 */
@Component
public class ProcurementTools {

    /** 模拟：供应商档案（实际应从 supplier 表查） */
    private static final Map<String, SupplierInfo> SUPPLIERS = Map.of(
            "SUP001", new SupplierInfo("深圳市恒信电子", true, true, "2026-12-31"),
            "SUP002", new SupplierInfo("东莞精工制造", true, false, "2026-06-30"),
            "SUP003", new SupplierInfo("某已冻结供应商", false, true, "2025-01-01")
    );

    private static final BigDecimal PRICE_LIMIT = new BigDecimal("50000");

    /**
     * 工具1：校验供应商资质（是否准入、是否冻结、资质是否过期）
     */
    @Tool(description = "校验供应商资质：传入供应商编码，返回该供应商是否准入、是否被冻结、资质有效期。审核采购单时必须先调用此工具。")
    public String checkSupplier(
            @ToolParam(description = "供应商编码，如 SUP001") String supplierCode) {
        SupplierInfo s = SUPPLIERS.get(supplierCode);
        if (s == null) {
            return "供应商编码 " + supplierCode + " 不存在，禁止下单。";
        }
        StringBuilder r = new StringBuilder();
        r.append("供应商：").append(s.name()).append("\n");
        r.append("是否准入：").append(s.approved() ? "是" : "否").append("\n");
        r.append("是否冻结：").append(s.frozen() ? "是（禁止下单）" : "否").append("\n");
        r.append("资质有效期至：").append(s.validUntil()).append("\n");
        if (!s.approved() || s.frozen()) {
            r.append("【结论】该供应商不可用于采购，请更换供应商。");
        } else {
            r.append("【结论】供应商资质正常，可以采购。");
        }
        return r.toString();
    }

    /**
     * 工具2：校验采购金额是否超权限（对应多级审批链）
     */
    @Tool(description = "校验采购单金额审批要求：传入金额，返回所需审批级别。超过5万需总监审批，超过20万需总经理审批。")
    public String checkApprovalChain(
            @ToolParam(description = "采购单金额（元）") BigDecimal amount) {
        if (amount.compareTo(new BigDecimal("200000")) > 0) {
            return "金额 " + amount + " 元，需【总经理 + 财务总监】两级审批。";
        }
        if (amount.compareTo(PRICE_LIMIT) > 0) {
            return "金额 " + amount + " 元，需【采购总监】审批。";
        }
        return "金额 " + amount + " 元，在采购经理审批权限内，无需上级审批。";
    }

    /**
     * 工具3：校验采购单价是否超标（对比历史均价）
     */
    @Tool(description = "校验采购单价：传入 SKU 编码和本次单价，对比历史均价，返回是否超价及超价比例。")
    public String validatePrice(
            @ToolParam(description = "SKU 编码") String sku,
            @ToolParam(description = "本次采购单价（元）") BigDecimal unitPrice) {
        // 模拟历史均价（实际应查 price_history 表）
        BigDecimal avg = switch (sku) {
            case "SKU1001" -> new BigDecimal("12.50");
            case "SKU1002" -> new BigDecimal("88.00");
            default -> new BigDecimal("10.00");
        };
        BigDecimal diff = unitPrice.subtract(avg)
                .divide(avg, 4, java.math.RoundingMode.HALF_UP)
                .multiply(new BigDecimal("100"));
        if (diff.compareTo(new BigDecimal("10")) > 0) {
            return "SKU " + sku + " 本次单价 " + unitPrice + " 元，历史均价 " + avg
                    + " 元，超价 " + diff.setScale(1) + "%，超过10%红线，需重新议价。";
        }
        return "SKU " + sku + " 单价 " + unitPrice + " 元，在历史均价合理范围内（均价 " + avg + " 元）。";
    }

    /**
     * 工具4：跨系统对账（采购单 / 入库单 / 应付单三方比对）
     */
    @Tool(description = "跨系统对账：传入采购单号，比对采购订单、入库单、应付单三者金额与数量，列出差异。用于排查对账不一致问题。")
    public String reconcileOrder(
            @ToolParam(description = "采购单号，如 PO20260001") String poNo) {
        // 模拟三单数据（实际应查 purchase_order / receipt / payable 三张表）
        Map<String, OrderData> data = Map.of(
                "PO20260001", new OrderData(new BigDecimal("50000"), 1000, new BigDecimal("50000"), 1000, new BigDecimal("50000")),
                "PO20260002", new OrderData(new BigDecimal("88000"), 1000, new BigDecimal("88000"), 980,  new BigDecimal("86240"))
        );
        OrderData d = data.get(poNo);
        if (d == null) {
            return "采购单 " + poNo + " 不存在或未找到三单数据。";
        }
        StringBuilder r = new StringBuilder();
        r.append("采购单 ").append(poNo).append(" 对账结果：\n");
        r.append("采购单：金额 ").append(d.poAmount()).append(" 元，数量 ").append(d.poQty()).append("\n");
        r.append("入库单：金额 ").append(d.receiptAmount()).append(" 元，数量 ").append(d.receiptQty()).append("\n");
        r.append("应付单：金额 ").append(d.payableAmount()).append(" 元\n");
        boolean qtyDiff = d.poQty() != d.receiptQty();
        boolean amtDiff = d.poAmount().compareTo(d.payableAmount()) != 0;
        if (!qtyDiff && !amtDiff) {
            r.append("【结论】三单一致，无差异。");
        } else {
            r.append("【结论】发现差异：");
            if (qtyDiff) r.append("入库数量比采购少 ").append(d.poQty() - d.receiptQty()).append(" 件；");
            if (amtDiff) r.append("应付金额与采购金额相差 ")
                    .append(d.poAmount().subtract(d.payableAmount())).append(" 元。");
        }
        return r.toString();
    }

    // ---- 内部记录 ----
    private record SupplierInfo(String name, boolean approved, boolean frozen, String validUntil) {}
    private record OrderData(BigDecimal poAmount, int poQty, BigDecimal receiptAmount,
                             int receiptQty, BigDecimal payableAmount) {}
}
