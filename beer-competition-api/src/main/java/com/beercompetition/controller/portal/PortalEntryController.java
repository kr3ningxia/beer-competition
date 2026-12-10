package com.beercompetition.controller.portal;

import com.beercompetition.common.result.Result;
import com.beercompetition.controller.support.FileResponseHelper;
import com.beercompetition.pojo.dto.PortalEntryDeliverySubmitRequest;
import com.beercompetition.pojo.dto.PortalEntryRefundRequest;
import com.beercompetition.pojo.dto.PortalEntrySubmitRequest;
import com.beercompetition.pojo.dto.PortalEntryUpdateRequest;
import com.beercompetition.pojo.vo.EntryDetailVO;
import com.beercompetition.pojo.vo.EntrySummaryVO;
import com.beercompetition.pojo.vo.PortalEntryLabelVO;
import com.beercompetition.pojo.vo.PortalMyParticipationVO;
import com.beercompetition.pojo.vo.RefundPreviewVO;
import com.beercompetition.registration.delivery.EntryDeliveryService;
import com.beercompetition.registration.entry.EntryDocumentService;
import com.beercompetition.registration.entry.PortalEntryService;
import com.beercompetition.registration.entry.PortalEntryMutationService;
import com.beercompetition.registration.payment.EntryPayableDetachService.CancelPreview;
import java.math.BigDecimal;
import com.beercompetition.registration.payment.EntryPaymentAdminService;
import com.beercompetition.registration.refund.EntryRefundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 厂商报名接口，承接报名提交、详情查看、寄样和退款申请。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/portal")
public class PortalEntryController {

    private final PortalEntryService portalEntryService;
    private final PortalEntryMutationService portalEntryMutationService;
    private final EntryDeliveryService entryDeliveryService;
    private final EntryPaymentAdminService entryPaymentAdminService;
    private final EntryRefundService entryRefundService;
    private final EntryDocumentService entryDocumentService;

    /**
     * 查询当前厂商的报名酒款列表。
     */
    @GetMapping("/entries")
    public Result<List<EntrySummaryVO>> entries() {
        return Result.success(portalEntryService.listPortalEntries());
    }

    /**
     * 查询当前厂商的报名酒款详情。
     */
    @GetMapping("/entries/{id}")
    public Result<EntryDetailVO> entryDetail(@PathVariable Long id) {
        return Result.success(portalEntryService.getPortalEntry(id));
    }

    /**
     * 当前厂商在报名截止前修改酒款资料，投递组别和现场标签保持不变。
     */
    @PutMapping("/entries/{id}")
    public Result<EntryDetailVO> updateEntry(@PathVariable Long id,
                                             @RequestBody @Valid PortalEntryUpdateRequest request) {
        return Result.success(portalEntryService.updatePortalEntry(id, request));
    }

    /**
     * 提交报名酒款寄样信息。
     */
    @PostMapping("/entries/{id}/delivery")
    public Result<EntryDetailVO> submitEntryDelivery(@PathVariable Long id,
                                                     @RequestBody @Valid PortalEntryDeliverySubmitRequest request) {
        return Result.success(entryDeliveryService.submitPortalEntryDelivery(id, request));
    }

    /**
     * 当前厂商取消待支付的报名酒款。
     */
    @GetMapping("/entries/{id}/cancel-preview")
    public Result<CancelPreview> previewCancel(@PathVariable Long id) {
        return Result.success(portalEntryMutationService.previewCancel(id));
    }

    @PostMapping("/entries/{id}/cancel")
    public Result<EntryDetailVO> cancelEntry(@PathVariable Long id,
                                             @RequestParam(required = false) BigDecimal expectedRemainingAmount) {
        return Result.success(portalEntryMutationService.cancelPortalEntry(id, expectedRemainingAmount));
    }

    /**
     * 测试环境模拟报名支付到账。
     */
    @PostMapping("/entries/{id}/payment/simulate")
    public Result<EntryDetailVO> simulatePayment(@PathVariable Long id) {
        return Result.success(entryPaymentAdminService.simulatePayment(id));
    }

    /**
     * 当前厂商对报名酒款发起退款申请。
     */
    @PostMapping("/entries/{id}/refund")
    public Result<EntryDetailVO> requestRefund(@PathVariable Long id,
                                               @RequestBody @Valid PortalEntryRefundRequest request) {
        return Result.success(entryRefundService.requestPortalEntryRefund(id, request));
    }

    @GetMapping("/entries/{id}/refund-preview")
    public Result<RefundPreviewVO> refundPreview(@PathVariable Long id) {
        return Result.success(entryRefundService.previewPortalEntryRefund(id));
    }

    /**
     * 向指定比赛提交新的报名酒款。
     */
    @PostMapping("/competitions/{competitionId}/entries")
    public Result<EntryDetailVO> submitEntry(@PathVariable Long competitionId,
                                             @RequestBody @Valid PortalEntrySubmitRequest request) {
        return Result.success(portalEntryService.submitPortalEntry(competitionId, request));
    }

    /**
     * 获取报名酒款瓶贴信息。
     */
    @GetMapping("/entries/{id}/label")
    public Result<PortalEntryLabelVO> entryLabel(@PathVariable Long id) {
        return Result.success(entryDocumentService.getPortalEntryLabel(id));
    }

    /**
     * 下载报名酒款的 A4 九宫格参赛标签 PDF。
     */
    @GetMapping("/entries/{id}/label/pdf")
    public ResponseEntity<byte[]> entryLabelPdf(@PathVariable Long id) {
        return FileResponseHelper.attachment(entryDocumentService.downloadPortalEntryLabelPdf(id));
    }

    @GetMapping("/entries/{id}/label/png")
    public ResponseEntity<byte[]> entryLabelPng(@PathVariable Long id) {
        return FileResponseHelper.attachment(entryDocumentService.downloadPortalEntryLabelPng(id));
    }

    /**
     * 查询当前厂商参赛首页聚合信息。
     */
    @GetMapping("/my")
    public Result<PortalMyParticipationVO> myParticipation() {
        return Result.success(portalEntryService.getPortalMyParticipation());
    }
}
