package com.beercompetition.controller.admin;

import com.beercompetition.common.result.PageResult;
import com.beercompetition.common.result.Result;
import com.beercompetition.controller.support.FileResponseHelper;
import com.beercompetition.pojo.dto.AdminEntryStatusRequest;
import com.beercompetition.pojo.dto.AdminOfflineRefundRequest;
import com.beercompetition.pojo.dto.AdminEntryBatchDeleteRequest;
import com.beercompetition.pojo.dto.AdminEntryDeleteRequest;
import com.beercompetition.pojo.dto.AdminEntryUpdateRequest;
import com.beercompetition.pojo.vo.AdminEntryDetailVO;
import com.beercompetition.pojo.vo.AdminEntryDeleteImpactVO;
import com.beercompetition.pojo.vo.AdminEntryDeleteResultVO;
import com.beercompetition.pojo.vo.AdminEntryVO;
import com.beercompetition.registration.entry.AdminEntryService;
import com.beercompetition.registration.payment.EntryPaymentAdminService;
import com.beercompetition.registration.refund.EntryRefundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

/**
 * 后台报名管理接口，负责报名列表、详情、支付收样和退款处理入口。
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/admin")
public class AdminEntryController {

    private final AdminEntryService adminEntryService;
    private final EntryPaymentAdminService entryPaymentAdminService;
    private final EntryRefundService entryRefundService;

    /**
     * 按复合条件分页查询后台报名列表。
     */
    @GetMapping("/entries")
    public Result<PageResult<AdminEntryVO>> entries(@RequestParam(required = false) Long competitionId,
                                                    @RequestParam(required = false) String status,
                                                    @RequestParam(required = false) String paymentStatus,
                                                    @RequestParam(required = false) String deliveryStatus,
                                                    @RequestParam(required = false) Long categoryId,
                                                    @RequestParam(required = false) Boolean assigned,
                                                    @RequestParam(required = false) String refundStatus,
                                                    @RequestParam(required = false) String keyword,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer pageSize) {
        return Result.success(adminEntryService.listAdminEntries(competitionId, status, paymentStatus, deliveryStatus,
                categoryId, assigned, refundStatus, keyword, page, pageSize));
    }

    /**
     * 查询后台报名详情。
     */
    @GetMapping("/entries/{id}")
    public Result<AdminEntryDetailVO> entryDetail(@PathVariable Long id) {
        return Result.success(adminEntryService.getAdminEntry(id));
    }

    /**
     * 更新后台可维护的报名资料。
     */
    @PutMapping("/entries/{id}")
    public Result<AdminEntryDetailVO> updateEntry(@PathVariable Long id,
                                                  @RequestBody @Valid AdminEntryUpdateRequest request) {
        return Result.success(adminEntryService.updateAdminEntry(id, request));
    }

    /**
     * 预览管理端删除酒款会影响的业务数据。
     */
    @GetMapping("/entries/{id}/delete-impact")
    public Result<AdminEntryDeleteImpactVO> entryDeleteImpact(@PathVariable Long id) {
        return Result.success(adminEntryService.getAdminEntryDeleteImpact(id));
    }

    /**
     * 执行带确认信息的管理端酒款删除。统一订单内的待支付酒款会先整单取消。
     */
    @PostMapping("/entries/{id}/administrative-delete")
    public Result<AdminEntryDeleteResultVO> administrativelyDeleteEntry(@PathVariable Long id,
                                                                       @RequestBody @Valid AdminEntryDeleteRequest request) {
        return Result.success(adminEntryService.administrativelyDeleteEntry(id, request));
    }

    /**
     * 批量清理已取消酒款。
     */
    @PostMapping("/entries/batch-delete")
    public Result<AdminEntryDeleteResultVO> batchDeleteEntries(@RequestBody @Valid AdminEntryBatchDeleteRequest request) {
        return Result.success(adminEntryService.administrativelyDeleteEntries(request));
    }

    /**
     * 后台确认报名支付到账。
     */
    @PostMapping("/entries/{id}/confirm-payment")
    public Result<String> confirmEntryPayment(@PathVariable Long id,
                                              @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        entryPaymentAdminService.confirmPayment(id, request);
        return Result.success("确认成功");
    }

    /**
     * 标记报名样品已入库。
     */
    @PostMapping("/entries/{id}/mark-stored")
    public Result<String> markEntryStored(@PathVariable Long id,
                                          @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        adminEntryService.markStored(id, request);
        return Result.success("入库成功");
    }

    /**
     * 撤销报名样品入库状态。
     */
    @PostMapping("/entries/{id}/unmark-stored")
    public Result<String> unmarkEntryStored(@PathVariable Long id,
                                            @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        adminEntryService.unmarkStored(id, request);
        return Result.success("撤销成功");
    }

    /**
     * 后台取消指定报名。统一付款订单内只取消当前酒款。
     */
    @PostMapping("/entries/{id}/cancel")
    public Result<String> cancelEntry(@PathVariable Long id,
                                      @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        adminEntryService.cancelEntry(id, request);
        return Result.success("取消成功");
    }

    /**
     * 整单取消统一付款订单，订单内全部酒款一起退出报名。
     */
    @PostMapping("/entries/{id}/cancel-order")
    public Result<Integer> cancelOrder(@PathVariable Long id,
                                       @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        return Result.success(adminEntryService.cancelOrder(id, request));
    }

    /**
     * 分页查询退款申请列表。
     */
    @GetMapping("/refunds")
    public Result<PageResult<AdminEntryVO>> refunds(@RequestParam(required = false) String status,
                                                    @RequestParam(required = false) Integer page,
                                                    @RequestParam(required = false) Integer pageSize) {
        return Result.success(entryRefundService.listAdminRefunds(status, page, pageSize));
    }

    /**
     * 审核通过退款申请并推进退款。
     */
    @PostMapping("/refunds/{id}/approve")
    public Result<String> approveRefund(@PathVariable Long id,
                                        @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        entryRefundService.approveRefund(id, request);
        return Result.success("退款已受理");
    }

    /**
     * 驳回退款申请并保留报名。
     */
    @PostMapping("/refunds/{id}/reject")
    public Result<String> rejectRefund(@PathVariable Long id,
                                       @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        entryRefundService.rejectRefund(id, request);
        return Result.success("已驳回退款");
    }

    /**
     * 确认人工处理的退款已经实际完成（银行卡或微信收款码）。
     */
    @PostMapping("/refunds/{id}/confirm-offline")
    public Result<String> completeOfflineRefund(
            @PathVariable Long id,
            @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        entryRefundService.completeOfflineRefund(id, request);
        return Result.success("退款已确认");
    }

    @PostMapping(value = "/refunds/{id}/register-offline", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<String> registerOfflineRefund(
            @PathVariable Long id,
            @Valid @ModelAttribute AdminOfflineRefundRequest request,
            @RequestPart("voucher") MultipartFile voucher) {
        entryRefundService.registerOfflineRefund(id, request, voucher);
        return Result.success("银行卡退款已完成");
    }

    /**
     * 对失败的退款申请发起重试。
     */
    @PostMapping("/refunds/{id}/retry")
    public Result<String> retryRefund(@PathVariable Long id,
                                      @RequestBody(required = false) @Valid AdminEntryStatusRequest request) {
        entryRefundService.retryRefund(id, request);
        return Result.success("退款重试成功");
    }

    @GetMapping("/refunds/{id}/offline-voucher")
    public ResponseEntity<byte[]> downloadOfflineRefundVoucher(@PathVariable Long id) {
        return FileResponseHelper.attachment(entryRefundService.downloadOfflineVoucher(id));
    }
}
