package com.beercompetition.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.beercompetition.common.context.BaseContext;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.common.util.SimpleXlsxBuilder;
import com.beercompetition.common.exception.ForbiddenException;
import com.beercompetition.common.exception.ResourceNotFoundException;
import com.beercompetition.competition.collection.CompetitionCollectionService;
import com.beercompetition.common.result.PageResult;
import com.beercompetition.competition.access.CompetitionAccessService;
import com.beercompetition.file.FileAccessService;
import com.beercompetition.mapper.AdminOperationLogMapper;
import com.beercompetition.mapper.BankTransferPaymentMapper;
import com.beercompetition.mapper.BeerEntryMapper;
import com.beercompetition.mapper.BreweryMapper;
import com.beercompetition.mapper.CompetitionCategoryMapper;
import com.beercompetition.mapper.CompetitionMapper;
import com.beercompetition.mapper.EntryPaymentMapper;
import com.beercompetition.mapper.EntryScanLabelMapper;
import com.beercompetition.mapper.FileAssetMapper;
import com.beercompetition.mapper.PortalAccountMapper;
import com.beercompetition.mapper.PaymentOrderItemMapper;
import com.beercompetition.mapper.PaymentOrderMapper;
import com.beercompetition.mapper.RegistrationBatchMapper;
import com.beercompetition.pojo.dto.AdminBankTransferProcessRequest;
import com.beercompetition.pojo.dto.PortalBankTransferSubmitRequest;
import com.beercompetition.pojo.dto.PortalPaymentOrderBankTransferRequest;
import com.beercompetition.pojo.dto.PortalOrganizerPaymentRequest;
import com.beercompetition.pojo.enums.BankTransferPaymentStatus;
import com.beercompetition.pojo.enums.EntryPayMethod;
import com.beercompetition.pojo.enums.EntryPaymentStatus;
import com.beercompetition.pojo.enums.EntryScanLabelStatus;
import com.beercompetition.pojo.enums.EntryStatus;
import com.beercompetition.pojo.enums.PaymentOrderStatus;
import com.beercompetition.pojo.po.AdminOperationLog;
import com.beercompetition.pojo.po.BankTransferPayment;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.Brewery;
import com.beercompetition.pojo.po.Competition;
import com.beercompetition.pojo.po.CompetitionCategory;
import com.beercompetition.pojo.po.EntryPayment;
import com.beercompetition.pojo.po.EntryScanLabel;
import com.beercompetition.pojo.po.FileAsset;
import com.beercompetition.pojo.po.PortalAccount;
import com.beercompetition.pojo.po.PaymentOrder;
import com.beercompetition.pojo.po.PaymentOrderItem;
import com.beercompetition.pojo.po.RegistrationBatch;
import com.beercompetition.pojo.vo.BankTransferAccountVO;
import com.beercompetition.pojo.vo.BankTransferEntryVO;
import com.beercompetition.pojo.vo.BankTransferVO;
import com.beercompetition.pojo.vo.BankTransferVoucherVO;
import com.beercompetition.pojo.vo.FileDownloadVO;
import com.beercompetition.properties.PlatformProperties;
import com.beercompetition.properties.StorageProperties;
import com.beercompetition.service.BankTransferPaymentService;
import com.beercompetition.service.BatchPaymentService;
import com.beercompetition.storage.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class BankTransferPaymentServiceImpl implements BankTransferPaymentService {

    private static final String BUSINESS_TYPE_BANK_TRANSFER_VOUCHER = "BANK_TRANSFER_VOUCHER";
    private static final String OWNER_TYPE_PORTAL_ACCOUNT = "PORTAL_ACCOUNT";
    private static final String TARGET_ENTRY = "BEER_ENTRY";
    private static final long MAX_VOUCHER_SIZE = 10L * 1024L * 1024L;
    private static final Set<String> VOUCHER_CONTENT_TYPES = Set.of(
            "image/jpeg",
            "image/png",
            "image/webp",
            "application/pdf"
    );
    private static final String XLSX_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final DateTimeFormatter EXPORT_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter EXPORT_FILE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final AdminOperationLogMapper adminOperationLogMapper;
    private final BankTransferPaymentMapper bankTransferPaymentMapper;
    private final BeerEntryMapper beerEntryMapper;
    private final BreweryMapper breweryMapper;
    private final CompetitionMapper competitionMapper;
    private final CompetitionCategoryMapper competitionCategoryMapper;
    private final EntryPaymentMapper entryPaymentMapper;
    private final EntryScanLabelMapper entryScanLabelMapper;
    private final FileAssetMapper fileAssetMapper;
    private final PortalAccountMapper portalAccountMapper;
    private final PaymentOrderMapper paymentOrderMapper;
    private final PaymentOrderItemMapper paymentOrderItemMapper;
    private final RegistrationBatchMapper registrationBatchMapper;
    private final BatchPaymentService batchPaymentService;
    private final FileStorageService fileStorageService;
    private final FileAccessService fileAccessService;
    private final StorageProperties storageProperties;
    private final PlatformProperties platformProperties;
    private final CompetitionAccessService competitionAccessService;
    private final CompetitionCollectionService competitionCollectionService;

    @Override
    public BankTransferAccountVO getAccount() {
        // 1) 返回固定收款账户信息
        return BankTransferAccountVO.builder()
                .accountName("上海啤事文化传播有限公司")
                .bankName("招商银行上海分行马当路支行")
                .accountNo("121941020210501")
                .remarkTip("转账时请务必备注厂牌名")
                .invoiceTip("如需开发票或有任何问题，请联系啤酒事务局小秘书微信")
                .serviceWechat(platformProperties.getServiceWechat())
                .build();
    }

    @Override
    public BankTransferVoucherVO uploadVoucher(MultipartFile file) {
        // 1) 校验当前厂牌账号和凭证文件
        PortalAccount account = requirePortalAccount();
        validateVoucherFile(file);
        String filename = sanitizeUploadFilename(file.getOriginalFilename(), "bank-transfer-voucher.pdf");
        byte[] bytes = readUploadBytes(file);

        // 2) 上传 OSS/本地存储并登记 file_asset
        String storagePath = fileStorageService.upload(BUSINESS_TYPE_BANK_TRANSFER_VOUCHER, filename, bytes);
        FileAsset asset = FileAsset.builder()
                .businessType(BUSINESS_TYPE_BANK_TRANSFER_VOUCHER)
                .ownerType(OWNER_TYPE_PORTAL_ACCOUNT)
                .ownerId(account.getId())
                .storageProvider(storageProperties.getProvider())
                .fileName(filename)
                .storagePath(storagePath)
                .publicUrl(null)
                .createTime(LocalDateTime.now())
                .build();
        fileAssetMapper.insert(asset);

        // 3) 返回前端可展示的文件信息
        return BankTransferVoucherVO.builder()
                .fileAssetId(asset.getId())
                .fileName(asset.getFileName())
                .publicUrl(null)
                .build();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO submitPortalTransfer(PortalBankTransferSubmitRequest request) {
        // 1) 参数规范化与账号校验
        PortalAccount account = requirePortalAccount();
        Brewery brewery = requireBrewery(account.getBreweryId());
        Long entryId = request.getEntryId();
        String payerName = defaultString(normalizeNullable(request.getPayerName()));
        String remark = defaultString(normalizeNullable(request.getRemark()));
        LocalDateTime submittedTime = LocalDateTime.now();
        LocalDateTime transferTime = request.getTransferTime() == null ? submittedTime : request.getTransferTime();

        // 2) 读取并校验当前酒款与支付记录
        BeerEntry entry = requireOwnedPayableEntry(entryId, brewery.getId());
        competitionCollectionService.requirePortalPaymentMethodEnabled(
                entry.getCompetitionId(), EntryPayMethod.BANK_TRANSFER);
        competitionCollectionService.requirePaymentRemark(entry.getCompetitionId(), remark);
        FileAsset voucher = requireVoucherAsset(request.getVoucherAssetId(), account.getId());
        EntryPayment payment = ensurePayment(entry);
        if (payment.getPaymentOrderId() != null) {
            throw new BaseException("该酒款已加入统一付款订单，请按整批提交银行转账");
        }

        // 3) 创建转账记录并锁定关联支付
        BankTransferPayment transfer = BankTransferPayment.builder()
                .transferNo(generateTransferNo())
                .breweryId(brewery.getId())
                .portalAccountId(account.getId())
                .competitionId(entry.getCompetitionId())
                .beerEntryId(entry.getId())
                .entryPaymentId(payment.getId())
                .amount(payment.getAmount())
                .payerName(payerName)
                .transferTime(transferTime)
                .remark(remark)
                .voucherAssetId(voucher.getId())
                .status(BankTransferPaymentStatus.SUBMITTED.name())
                .submittedTime(submittedTime)
                .build();
        bankTransferPaymentMapper.insert(transfer);
        attachOrganizer(voucher, entry.getCompetitionId());
        payment.setStatus(EntryPaymentStatus.PENDING_CONFIRM.name());
        payment.setPayMethod(EntryPayMethod.BANK_TRANSFER.name());
        payment.setBankTransferId(transfer.getId());
        entryPaymentMapper.updateById(payment);

        // 4) 返回转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(transfer.getId()), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO submitPortalOrderTransfer(Long orderId, PortalPaymentOrderBankTransferRequest request) {
        // 1) 校验当前厂商、付款订单和凭证归属
        PortalAccount account = requirePortalAccount();
        Brewery brewery = requireBrewery(account.getBreweryId());
        PaymentOrder order = paymentOrderMapper.selectById(orderId);
        if (order == null) {
            throw new ResourceNotFoundException("支付订单不存在");
        }
        RegistrationBatch batch = registrationBatchMapper.selectById(order.getRegistrationBatchId());
        if (batch == null || !Objects.equals(batch.getBreweryId(), brewery.getId())) {
            throw new ForbiddenException("无权操作该支付订单");
        }
        competitionCollectionService.requirePortalPaymentMethodEnabled(
                batch.getCompetitionId(), EntryPayMethod.BANK_TRANSFER);
        competitionCollectionService.requirePaymentRemark(
                batch.getCompetitionId(), normalizeNullable(request.getRemark()));
        FileAsset voucher = requireVoucherAsset(request.getVoucherAssetId(), account.getId());
        LocalDateTime submittedTime = LocalDateTime.now();
        LocalDateTime transferTime = request.getTransferTime() == null ? submittedTime : request.getTransferTime();

        // 2) 创建一笔覆盖整个报名批次的转账记录
        BankTransferPayment transfer = BankTransferPayment.builder()
                .transferNo(generateTransferNo())
                .breweryId(brewery.getId())
                .portalAccountId(account.getId())
                .competitionId(batch.getCompetitionId())
                .paymentOrderId(order.getId())
                .amount(order.getAmount())
                .payerName(defaultString(normalizeNullable(request.getPayerName())))
                .transferTime(transferTime)
                .remark(defaultString(normalizeNullable(request.getRemark())))
                .voucherAssetId(voucher.getId())
                .status(BankTransferPaymentStatus.SUBMITTED.name())
                .submittedTime(submittedTime)
                .build();
        bankTransferPaymentMapper.insert(transfer);
        attachOrganizer(voucher, batch.getCompetitionId());

        // 3) 锁定聚合订单和全部酒款付款状态
        batchPaymentService.markBankTransferPending(order.getId(), transfer.getId());

        // 4) 返回转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(transfer.getId()), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO submitPortalOrganizerPayment(Long orderId, PortalOrganizerPaymentRequest request) {
        PortalAccount account = requirePortalAccount();
        PaymentOrder order = paymentOrderMapper.selectById(orderId);
        if (order == null) throw new ResourceNotFoundException("支付订单不存在");
        RegistrationBatch batch = registrationBatchMapper.selectById(order.getRegistrationBatchId());
        if (batch == null || !Objects.equals(batch.getBreweryId(), account.getBreweryId())) {
            throw new ForbiddenException("无权操作该支付订单");
        }
        competitionCollectionService.requirePortalPaymentMethodEnabled(
                batch.getCompetitionId(), EntryPayMethod.WECHAT_QR);
        competitionCollectionService.requirePaymentRemark(
                batch.getCompetitionId(), normalizeNullable(request == null ? null : request.getRemark()));
        if (!PaymentOrderStatus.UNPAID.name().equals(order.getStatus())
                && !PaymentOrderStatus.EXPIRED.name().equals(order.getStatus())) {
            throw new BaseException("当前订单不能提交付款确认");
        }
        LocalDateTime submittedTime = LocalDateTime.now();
        BankTransferPayment transfer = BankTransferPayment.builder()
                .transferNo("QR-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24).toUpperCase(Locale.ROOT))
                .breweryId(batch.getBreweryId()).portalAccountId(account.getId())
                .competitionId(batch.getCompetitionId()).paymentOrderId(order.getId())
                .amount(order.getAmount()).remark(defaultString(normalizeNullable(request == null ? null : request.getRemark())))
                .status(BankTransferPaymentStatus.SUBMITTED.name())
                .transferTime(submittedTime)
                .submittedTime(submittedTime)
                .build();
        bankTransferPaymentMapper.insert(transfer);
        batchPaymentService.markOrganizerPaymentPending(order.getId(), transfer.getId());
        if (competitionCollectionService.shouldSkipPaymentConfirmation(batch.getCompetitionId())) {
            transfer.setStatus(BankTransferPaymentStatus.CONFIRMED.name());
            transfer.setAdminNote("已开启跳过付款确认，厂商提交后自动确认到账");
            transfer.setProcessedTime(LocalDateTime.now());
            bankTransferPaymentMapper.updateById(transfer);
            batchPaymentService.confirmOrganizerPayment(order.getId(), transfer.getId(), null);
        }
        return toBankTransferVO(bankTransferPaymentMapper.selectById(transfer.getId()), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO updatePortalOrganizerPayment(Long orderId, PortalOrganizerPaymentRequest request) {
        // 1) 校验当前厂牌、待确认收款订单与转账记录
        PortalAccount account = requirePortalAccount();
        PaymentOrder order = paymentOrderMapper.selectById(orderId);
        if (order == null || order.getBankTransferId() == null) {
            throw new ResourceNotFoundException("待确认的付款信息不存在");
        }
        if (!PaymentOrderStatus.PENDING_CONFIRM.name().equals(order.getStatus())
                || !EntryPayMethod.WECHAT_QR.name().equals(order.getPayMethod())) {
            throw new BaseException("当前付款备注不能修改");
        }
        RegistrationBatch batch = registrationBatchMapper.selectById(order.getRegistrationBatchId());
        if (batch == null || !Objects.equals(batch.getBreweryId(), account.getBreweryId())) {
            throw new ForbiddenException("无权修改该支付订单");
        }
        BankTransferPayment transfer = requireTransfer(order.getBankTransferId());
        if (!BankTransferPaymentStatus.SUBMITTED.name().equals(transfer.getStatus())
                || !Objects.equals(transfer.getPaymentOrderId(), orderId)) {
            throw new BaseException("当前付款备注不能修改");
        }

        // 2) 仅更新付款备注
        String remark = normalizeNullable(request == null ? null : request.getRemark());
        competitionCollectionService.requirePaymentRemark(batch.getCompetitionId(), remark);
        transfer.setRemark(defaultString(remark));
        bankTransferPaymentMapper.updateById(transfer);

        // 3) 返回最新转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(transfer.getId()), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO updatePortalOrderTransfer(Long orderId, PortalPaymentOrderBankTransferRequest request) {
        // 1) 校验当前厂商、聚合订单和待确认转账记录
        PortalAccount account = requirePortalAccount();
        PaymentOrder order = paymentOrderMapper.selectById(orderId);
        if (order == null || order.getBankTransferId() == null) {
            throw new ResourceNotFoundException("待确认的转账信息不存在");
        }
        RegistrationBatch batch = registrationBatchMapper.selectById(order.getRegistrationBatchId());
        if (batch == null || !Objects.equals(batch.getBreweryId(), account.getBreweryId())) {
            throw new ForbiddenException("无权修改该支付订单");
        }
        BankTransferPayment transfer = requireTransfer(order.getBankTransferId());
        if (!BankTransferPaymentStatus.SUBMITTED.name().equals(transfer.getStatus())
                || !Objects.equals(transfer.getPaymentOrderId(), orderId)) {
            throw new BaseException("当前转账信息不能修改");
        }

        // 2) 校验凭证并更新付款信息
        FileAsset voucher = requireVoucherAsset(request.getVoucherAssetId(), account.getId());
        if (request.getPayerName() != null) {
            transfer.setPayerName(normalizeNullable(request.getPayerName()));
        }
        if (request.getTransferTime() != null) {
            transfer.setTransferTime(request.getTransferTime());
        }
        String remark = normalizeNullable(request.getRemark());
        competitionCollectionService.requirePaymentRemark(batch.getCompetitionId(), remark);
        transfer.setRemark(defaultString(remark));
        transfer.setVoucherAssetId(voucher.getId());
        bankTransferPaymentMapper.updateById(transfer);
        attachOrganizer(voucher, transfer.getCompetitionId());

        // 3) 返回最新转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(transfer.getId()), true);
    }

    @Override
    public BankTransferVO getPortalTransfer(Long id) {
        // 1) 校验当前厂牌归属
        PortalAccount account = requirePortalAccount();
        BankTransferPayment transfer = requireTransfer(id);
        if (!Objects.equals(transfer.getPortalAccountId(), account.getId())) {
            throw new ForbiddenException("无权查看该转账记录");
        }

        // 2) 返回转账详情
        return toBankTransferVO(transfer, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO updatePortalTransfer(Long id, PortalBankTransferSubmitRequest request) {
        // 1) 校验当前厂牌归属和转账状态
        PortalAccount account = requirePortalAccount();
        BankTransferPayment transfer = requireTransfer(id);
        if (!Objects.equals(transfer.getPortalAccountId(), account.getId())) {
            throw new ForbiddenException("无权修改该转账记录");
        }
        if (!BankTransferPaymentStatus.SUBMITTED.name().equals(transfer.getStatus())) {
            throw new BaseException("只有待确认的转账可以修改");
        }
        if (!Objects.equals(transfer.getBeerEntryId(), request.getEntryId())) {
            throw new BaseException("不能修改到其他报名酒款");
        }

        // 2) 校验凭证并更新付款信息
        String payerName = normalizeNullable(request.getPayerName());
        String normalizedRemark = normalizeNullable(request.getRemark());
        competitionCollectionService.requirePaymentRemark(transfer.getCompetitionId(), normalizedRemark);
        String remark = defaultString(normalizedRemark);
        FileAsset voucher = requireVoucherAsset(request.getVoucherAssetId(), account.getId());
        if (request.getPayerName() != null) {
            transfer.setPayerName(payerName);
        }
        if (request.getTransferTime() != null) {
            transfer.setTransferTime(request.getTransferTime());
        }
        transfer.setRemark(remark);
        transfer.setVoucherAssetId(voucher.getId());
        bankTransferPaymentMapper.updateById(transfer);
        attachOrganizer(voucher, transfer.getCompetitionId());

        // 3) 返回更新后的转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(id), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO cancelPortalTransfer(Long id) {
        // 1) 校验当前厂牌归属和转账状态
        PortalAccount account = requirePortalAccount();
        BankTransferPayment transfer = requireTransfer(id);
        if (!Objects.equals(transfer.getPortalAccountId(), account.getId())) {
            throw new ForbiddenException("无权取消该转账记录");
        }
        if (!BankTransferPaymentStatus.SUBMITTED.name().equals(transfer.getStatus())) {
            throw new BaseException("当前转账记录不能取消");
        }

        // 2) 取消转账并释放关联支付
        transfer.setStatus(BankTransferPaymentStatus.CANCELED.name());
        transfer.setProcessedTime(LocalDateTime.now());
        bankTransferPaymentMapper.updateById(transfer);
        resetRelatedPayment(transfer, BankTransferPaymentStatus.CANCELED.name(), null);

        // 3) 返回转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(id), true);
    }

    @Override
    public PageResult<BankTransferVO> listAdminTransfers(String status, Long competitionId, String keyword,
                                                         Integer page, Integer pageSize) {
        // 1) 参数规范化并查询转账记录
        int currentPage = Math.max(page == null ? 1 : page, 1);
        int currentPageSize = Math.min(Math.max(pageSize == null ? 30 : pageSize, 1), 100);
        String normalizedStatus = normalizeNullable(status);
        String normalizedKeyword = normalizeNullable(keyword);
        Long organizerId = competitionAccessService.canAccessAllOrganizers()
                ? null : competitionAccessService.requireCurrentOrganizerId();
        if (competitionId != null) {
            competitionAccessService.requireCompetitionAccess(competitionId);
        }
        List<BankTransferVO> filtered = bankTransferPaymentMapper.selectAdminTransfers(normalizedStatus, competitionId, organizerId)
                .stream()
                .map(transfer -> toBankTransferVO(transfer, false))
                .filter(item -> !StringUtils.hasText(normalizedKeyword) || matchesKeyword(item, normalizedKeyword))
                .toList();

        // 2) 内存分页并返回
        int fromIndex = Math.min((currentPage - 1) * currentPageSize, filtered.size());
        int toIndex = Math.min(fromIndex + currentPageSize, filtered.size());
        return new PageResult<>(filtered.size(), filtered.subList(fromIndex, toIndex));
    }

    @Override
    public FileDownloadVO exportAdminTransfers(String status, Long competitionId, String keyword) {
        // 1) 按当前筛选条件取全部记录（不分页）
        String normalizedStatus = normalizeNullable(status);
        String normalizedKeyword = normalizeNullable(keyword);
        Long organizerId = competitionAccessService.canAccessAllOrganizers()
                ? null : competitionAccessService.requireCurrentOrganizerId();
        if (competitionId != null) {
            competitionAccessService.requireCompetitionAccess(competitionId);
        }
        List<BankTransferVO> items = bankTransferPaymentMapper.selectAdminTransfers(normalizedStatus, competitionId, organizerId)
                .stream()
                .map(transfer -> toBankTransferVO(transfer, true))
                .filter(item -> !StringUtils.hasText(normalizedKeyword) || matchesKeyword(item, normalizedKeyword))
                .toList();

        // 2) 生成转账汇总与酒款明细两个工作表
        List<List<String>> summaryRows = new ArrayList<>();
        summaryRows.add(List.of("序号", "提交时间", "厂牌", "厂牌手机号", "赛事", "付款方式", "金额（元）",
                "付款人", "转账时间", "付款备注", "凭证文件", "状态", "酒款数", "处理时间", "处理说明"));
        List<List<String>> detailRows = new ArrayList<>();
        detailRows.add(List.of("序号", "厂牌", "厂牌手机号", "赛事", "酒款名称", "参赛编号", "投递组别",
                "风格", "金额（元）", "转账状态", "提交时间"));

        int sequence = 1;
        for (BankTransferVO item : items) {
            String sequenceText = String.valueOf(sequence++);
            summaryRows.add(List.of(
                    sequenceText,
                    exportTime(item.getSubmittedTime()),
                    exportText(item.getBreweryName()),
                    exportText(item.getBreweryPhone()),
                    exportText(item.getCompetitionName()),
                    transferMethodLabel(item),
                    exportMoney(item.getAmount()),
                    exportText(item.getPayerName()),
                    exportTime(item.getTransferTime()),
                    exportText(item.getRemark()),
                    exportText(item.getVoucherFileName()),
                    transferStatusLabel(item.getStatus()),
                    item.getEntryCount() == null ? "0" : String.valueOf(item.getEntryCount()),
                    exportTime(item.getProcessedTime()),
                    exportText(item.getAdminNote())
            ));
            List<BankTransferEntryVO> entries = item.getEntries() == null ? List.of() : item.getEntries();
            for (BankTransferEntryVO entry : entries) {
                detailRows.add(List.of(
                        sequenceText,
                        exportText(item.getBreweryName()),
                        exportText(item.getBreweryPhone()),
                        exportText(item.getCompetitionName()),
                        exportText(entry.getEntryName()),
                        exportText(entry.getShortCode()),
                        exportText(entry.getCategoryName()),
                        exportText(entry.getStyle()),
                        exportMoney(entry.getAmount()),
                        transferStatusLabel(item.getStatus()),
                        exportTime(item.getSubmittedTime())
                ));
            }
        }

        byte[] content = SimpleXlsxBuilder.build(List.of(
                new SimpleXlsxBuilder.Sheet("转账记录", summaryRows,
                        List.of(6, 20, 26, 16, 28, 14, 14, 16, 20, 36, 26, 8, 8, 20, 34)),
                new SimpleXlsxBuilder.Sheet("酒款明细", detailRows,
                        List.of(6, 26, 16, 28, 24, 14, 16, 24, 12, 8, 20))
        ));
        String statusText = StringUtils.hasText(status) ? transferStatusLabel(status) : "全部状态";
        return FileDownloadVO.builder()
                .fileName("转账确认-" + statusText + "-"
                        + LocalDateTime.now().format(EXPORT_FILE_TIME_FORMAT) + ".xlsx")
                .contentType(XLSX_CONTENT_TYPE)
                .content(content)
                .build();
    }

    @Override
    public BankTransferVO getAdminTransfer(Long id) {
        // 1) 查询转账详情
        return toBankTransferVO(requireAdminTransfer(id), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO confirmTransfer(Long id, AdminBankTransferProcessRequest request) {
        // 1) 校验转账状态
        BankTransferPayment transfer = requireAdminTransfer(id);
        if (!BankTransferPaymentStatus.SUBMITTED.name().equals(transfer.getStatus())) {
            throw new BaseException("只有待确认的转账可以确认到账");
        }

        // 2) 推进转账、支付和报名状态
        LocalDateTime now = LocalDateTime.now();
        transfer.setStatus(BankTransferPaymentStatus.CONFIRMED.name());
        transfer.setAdminId(BaseContext.getCurrentId());
        transfer.setAdminNote(normalizeNullable(request == null ? null : request.getAdminNote()));
        transfer.setProcessedTime(now);
        bankTransferPaymentMapper.updateById(transfer);
        if (transfer.getPaymentOrderId() != null && transfer.getEntryPaymentId() == null) {
            if (transfer.getTransferNo() != null && transfer.getTransferNo().startsWith("QR-")) {
                batchPaymentService.confirmOrganizerPayment(transfer.getPaymentOrderId(), transfer.getId(), BaseContext.getCurrentId());
            } else {
                batchPaymentService.confirmBankTransfer(transfer.getPaymentOrderId(), transfer.getId(), BaseContext.getCurrentId());
            }
            return toBankTransferVO(bankTransferPaymentMapper.selectById(id), true);
        }
        EntryPayment payment = entryPaymentMapper.selectById(transfer.getEntryPaymentId());
        BeerEntry entry = beerEntryMapper.selectById(transfer.getBeerEntryId());
        if (payment == null || entry == null) {
            throw new BaseException("转账关联酒款数据异常");
        }
        payment.setStatus(EntryPaymentStatus.PAID.name());
        payment.setPayMethod(EntryPayMethod.BANK_TRANSFER.name());
        payment.setPaidAmount(payment.getAmount());
        payment.setPaidTime(now);
        payment.setConfirmedByAdminId(BaseContext.getCurrentId());
        payment.setConfirmRemark(transfer.getAdminNote());
        entryPaymentMapper.updateById(payment);
        if (EntryStatus.PENDING_PAYMENT.name().equals(entry.getStatus())) {
            entry.setStatus(EntryStatus.REGISTERED.name());
            beerEntryMapper.updateById(entry);
        }
        writeEntryLog("ENTRY_BANK_TRANSFER_CONFIRM", entry.getUuid(), "银行转账确认到账");

        // 3) 返回转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(id), true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public BankTransferVO rejectTransfer(Long id, AdminBankTransferProcessRequest request) {
        // 1) 校验转账状态
        BankTransferPayment transfer = requireAdminTransfer(id);
        if (!BankTransferPaymentStatus.SUBMITTED.name().equals(transfer.getStatus())) {
            throw new BaseException("只有待确认的转账可以驳回");
        }

        // 2) 驳回转账并释放关联支付
        String adminNote = normalizeRequired(request == null ? null : request.getAdminNote(), "请填写驳回原因");
        transfer.setStatus(BankTransferPaymentStatus.REJECTED.name());
        transfer.setAdminId(BaseContext.getCurrentId());
        transfer.setAdminNote(adminNote);
        transfer.setProcessedTime(LocalDateTime.now());
        bankTransferPaymentMapper.updateById(transfer);
        resetRelatedPayment(transfer, BankTransferPaymentStatus.REJECTED.name(), adminNote);

        // 3) 返回转账详情
        return toBankTransferVO(bankTransferPaymentMapper.selectById(id), true);
    }

    @Override
    public FileDownloadVO downloadVoucher(Long id) {
        // 1) 查询转账与凭证资产
        BankTransferPayment transfer = requireAdminTransfer(id);
        if (transfer.getVoucherAssetId() == null) {
            throw new ResourceNotFoundException("该转账记录没有上传凭证");
        }
        FileAsset asset = fileAssetMapper.selectById(transfer.getVoucherAssetId());
        if (asset == null) {
            throw new ResourceNotFoundException("凭证文件不存在");
        }

        // 2) 读取文件内容并返回
        return fileAccessService.download(asset.getId());
    }

    @Override
    public FileDownloadVO downloadPortalVoucher(Long id) {
        PortalAccount account = requirePortalAccount();
        BankTransferPayment transfer = requireTransfer(id);
        if (!Objects.equals(transfer.getPortalAccountId(), account.getId())) {
            throw new ForbiddenException("无权查看该转账记录");
        }
        if (transfer.getVoucherAssetId() == null) {
            throw new ResourceNotFoundException("该转账记录没有上传凭证");
        }
        return fileAccessService.download(transfer.getVoucherAssetId());
    }

    private void resetRelatedPayment(BankTransferPayment transfer, String actionStatus, String note) {
        if (transfer.getPaymentOrderId() != null && transfer.getEntryPaymentId() == null) {
            batchPaymentService.resetBankTransfer(transfer.getPaymentOrderId(), transfer.getId());
            return;
        }
        EntryPayment payment = entryPaymentMapper.selectById(transfer.getEntryPaymentId());
        BeerEntry entry = beerEntryMapper.selectById(transfer.getBeerEntryId());
        if (payment != null && EntryPaymentStatus.PENDING_CONFIRM.name().equals(payment.getStatus())
                && Objects.equals(payment.getBankTransferId(), transfer.getId())) {
            entryPaymentMapper.update(null, new LambdaUpdateWrapper<EntryPayment>()
                    .eq(EntryPayment::getId, payment.getId())
                    .set(EntryPayment::getStatus, EntryPaymentStatus.UNPAID.name())
                    .set(EntryPayment::getPayMethod, EntryPayMethod.MANUAL.name())
                    .set(EntryPayment::getBankTransferId, null)
                    .set(EntryPayment::getConfirmRemark, note));
        }
        if (entry != null && BankTransferPaymentStatus.REJECTED.name().equals(actionStatus)) {
            writeEntryLog("ENTRY_BANK_TRANSFER_REJECT", entry.getUuid(), "银行转账被驳回");
        }
    }

    private BeerEntry requireOwnedPayableEntry(Long entryId, Long breweryId) {
        BeerEntry entry = beerEntryMapper.selectById(entryId);
        if (entry == null || !Objects.equals(entry.getBreweryId(), breweryId)) {
            throw new BaseException("酒款不存在或不属于当前厂牌");
        }
        if (!EntryStatus.PENDING_PAYMENT.name().equals(entry.getStatus())) {
            throw new BaseException("只有待支付酒款可以提交银行转账");
        }
        return entry;
    }

    private EntryPayment ensurePayment(BeerEntry entry) {
        EntryPayment payment = entryPaymentMapper.selectOne(new LambdaQueryWrapper<EntryPayment>()
                .eq(EntryPayment::getBeerEntryId, entry.getId())
                .last("LIMIT 1"));
        if (payment == null) {
            Competition competition = competitionMapper.selectById(entry.getCompetitionId());
            payment = EntryPayment.builder()
                    .beerEntryId(entry.getId())
                    .amount(resolveEntryFee(competition, LocalDateTime.now()))
                    .status(EntryPaymentStatus.UNPAID.name())
                    .payMethod(EntryPayMethod.MANUAL.name())
                    .build();
            entryPaymentMapper.insert(payment);
        }
        if (!EntryPaymentStatus.UNPAID.name().equals(payment.getStatus())
                && !EntryPaymentStatus.EXPIRED.name().equals(payment.getStatus())) {
            throw new BaseException("这款酒已支付或正在等待转账确认");
        }
        return payment;
    }

    private BankTransferVO toBankTransferVO(BankTransferPayment transfer, boolean includeDetails) {
        Competition competition = competitionMapper.selectById(transfer.getCompetitionId());
        Brewery brewery = breweryMapper.selectById(transfer.getBreweryId());
        FileAsset voucher = transfer.getVoucherAssetId() == null ? null : fileAssetMapper.selectById(transfer.getVoucherAssetId());
        BeerEntry entry = transfer.getBeerEntryId() == null ? null : beerEntryMapper.selectById(transfer.getBeerEntryId());
        PaymentOrder order = transfer.getPaymentOrderId() == null ? null : paymentOrderMapper.selectById(transfer.getPaymentOrderId());
        RegistrationBatch batch = order == null ? null : registrationBatchMapper.selectById(order.getRegistrationBatchId());
        int entryCount = order == null ? 1 : Math.toIntExact(paymentOrderItemMapper.selectCount(
                new LambdaQueryWrapper<PaymentOrderItem>()
                        .eq(PaymentOrderItem::getPaymentOrderId, order.getId())));
        CompetitionCategory category = !includeDetails || entry == null ? null : competitionCategoryMapper.selectById(entry.getCategoryId());
        EntryScanLabel label = !includeDetails || entry == null ? null : entryScanLabelMapper.selectOne(new LambdaQueryWrapper<EntryScanLabel>()
                .eq(EntryScanLabel::getBeerEntryId, entry.getId())
                .eq(EntryScanLabel::getStatus, EntryScanLabelStatus.ACTIVE.name())
                .last("LIMIT 1"));
        List<BankTransferEntryVO> entries = includeDetails ? resolveTransferEntries(order, entry, transfer.getAmount()) : List.of();
        return BankTransferVO.builder()
                .id(transfer.getId())
                .transferNo(transfer.getTransferNo())
                .competitionId(transfer.getCompetitionId())
                .paymentOrderId(transfer.getPaymentOrderId())
                .batchNo(batch == null ? null : batch.getBatchNo())
                .competitionName(competition == null ? null : competition.getName())
                .competitionCode(competition == null ? null : competition.getCode())
                .breweryId(transfer.getBreweryId())
                .breweryName(brewery == null ? null : brewery.getCompanyName())
                .breweryPhone(brewery == null ? null : brewery.getPhone())
                .portalAccountId(transfer.getPortalAccountId())
                .entryId(transfer.getBeerEntryId())
                .paymentId(transfer.getEntryPaymentId())
                .entryName(entry == null ? null : entry.getName())
                .shortCode(label == null ? null : label.getShortCode())
                .categoryName(category == null ? null : category.getName())
                .style(entry == null ? null : entry.getStyle())
                .amount(transfer.getAmount())
                .entryCount(entryCount)
                .entries(entries)
                .payerName(transfer.getPayerName())
                .transferTime(transfer.getTransferTime())
                .remark(transfer.getRemark())
                .voucherAssetId(transfer.getVoucherAssetId())
                .voucherFileName(voucher == null ? null : voucher.getFileName())
                .voucherPublicUrl(null)
                .status(transfer.getStatus())
                .adminId(transfer.getAdminId())
                .adminNote(transfer.getAdminNote())
                .submittedTime(transfer.getSubmittedTime())
                .processedTime(transfer.getProcessedTime())
                .build();
    }

    private List<BankTransferEntryVO> resolveTransferEntries(PaymentOrder order, BeerEntry legacyEntry,
                                                              BigDecimal legacyAmount) {
        if (order == null) {
            BankTransferEntryVO entry = toBankTransferEntryVO(legacyEntry, legacyAmount);
            return entry == null ? List.of() : List.of(entry);
        }
        return paymentOrderItemMapper.selectList(new LambdaQueryWrapper<PaymentOrderItem>()
                        .eq(PaymentOrderItem::getPaymentOrderId, order.getId())
                        .orderByAsc(PaymentOrderItem::getId))
                .stream()
                .map(item -> toBankTransferEntryVO(beerEntryMapper.selectById(item.getBeerEntryId()), item.getAmount()))
                .filter(Objects::nonNull)
                .toList();
    }

    private BankTransferEntryVO toBankTransferEntryVO(BeerEntry entry, BigDecimal amount) {
        if (entry == null) {
            return null;
        }
        CompetitionCategory category = competitionCategoryMapper.selectById(entry.getCategoryId());
        EntryScanLabel label = entryScanLabelMapper.selectOne(new LambdaQueryWrapper<EntryScanLabel>()
                .eq(EntryScanLabel::getBeerEntryId, entry.getId())
                .eq(EntryScanLabel::getStatus, EntryScanLabelStatus.ACTIVE.name())
                .last("LIMIT 1"));
        return BankTransferEntryVO.builder()
                .entryId(entry.getId())
                .entryName(entry.getName())
                .shortCode(label == null ? null : label.getShortCode())
                .categoryName(category == null ? null : category.getName())
                .style(entry.getStyle())
                .amount(amount)
                .build();
    }

    private boolean matchesKeyword(BankTransferVO item, String keyword) {
        String normalized = keyword.toLowerCase(Locale.ROOT);
        return contains(item.getTransferNo(), normalized)
                || contains(item.getBreweryName(), normalized)
                || contains(item.getCompetitionName(), normalized)
                || contains(item.getEntryName(), normalized)
                || contains(item.getRemark(), normalized)
                || contains(item.getPayerName(), normalized);
    }

    private boolean contains(String value, String keyword) {
        return StringUtils.hasText(value) && value.toLowerCase(Locale.ROOT).contains(keyword);
    }

    private String transferStatusLabel(String status) {
        if (!StringUtils.hasText(status)) {
            return "-";
        }
        return switch (status) {
            case "SUBMITTED" -> "待确认";
            case "CONFIRMED" -> "已确认";
            case "REJECTED" -> "已驳回";
            case "CANCELED" -> "已取消";
            default -> status;
        };
    }

    private String transferMethodLabel(BankTransferVO item) {
        String transferNo = item.getTransferNo();
        return transferNo != null && transferNo.startsWith("QR-") ? "赛事收款码" : "银行转账";
    }

    private String exportText(String value) {
        return value == null ? "" : value;
    }

    private String exportMoney(BigDecimal value) {
        return value == null ? "" : value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private String exportTime(LocalDateTime value) {
        return value == null ? "" : value.format(EXPORT_TIME_FORMAT);
    }

    private String defaultString(String value) {
        return value == null ? "" : value;
    }

    private PortalAccount requirePortalAccount() {
        PortalAccount account = portalAccountMapper.selectById(BaseContext.getCurrentId());
        if (account == null) {
            throw new ForbiddenException("请先登录厂牌账号");
        }
        return account;
    }

    private Brewery requireBrewery(Long breweryId) {
        Brewery brewery = breweryMapper.selectById(breweryId);
        if (brewery == null) {
            throw new ResourceNotFoundException("厂牌不存在");
        }
        return brewery;
    }

    private BankTransferPayment requireTransfer(Long id) {
        BankTransferPayment transfer = bankTransferPaymentMapper.selectById(id);
        if (transfer == null) {
            throw new ResourceNotFoundException("转账记录不存在");
        }
        return transfer;
    }

    private BankTransferPayment requireAdminTransfer(Long id) {
        BankTransferPayment transfer = requireTransfer(id);
        competitionAccessService.requireCompetitionAccess(transfer.getCompetitionId());
        return transfer;
    }

    private FileAsset requireVoucherAsset(Long assetId, Long portalAccountId) {
        if (assetId == null) {
            throw new BaseException("请上传付款凭证");
        }
        FileAsset asset = fileAssetMapper.selectById(assetId);
        if (asset == null || !BUSINESS_TYPE_BANK_TRANSFER_VOUCHER.equals(asset.getBusinessType())) {
            throw new BaseException("转账凭证不存在");
        }
        if (!OWNER_TYPE_PORTAL_ACCOUNT.equals(asset.getOwnerType())
                || !Objects.equals(asset.getOwnerId(), portalAccountId)) {
            throw new BaseException("转账凭证不存在");
        }
        return asset;
    }

    private BigDecimal resolveEntryFee(Competition competition, LocalDateTime now) {
        if (competition == null) {
            return BigDecimal.ZERO;
        }
        if (competition.getEarlyBirdFee() != null
                && competition.getEarlyBirdDeadline() != null
                && !now.isAfter(competition.getEarlyBirdDeadline())) {
            return competition.getEarlyBirdFee();
        }
        return competition.getEntryFee() == null ? BigDecimal.ZERO : competition.getEntryFee();
    }

    private void validateVoucherFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BaseException("请选择转账凭证");
        }
        if (file.getSize() > MAX_VOUCHER_SIZE) {
            throw new BaseException("转账凭证不能超过 10MB");
        }
        String filename = sanitizeUploadFilename(file.getOriginalFilename(), "bank-transfer-voucher.pdf").toLowerCase(Locale.ROOT);
        String contentType = file.getContentType();
        boolean allowedExtension = filename.endsWith(".jpg")
                || filename.endsWith(".jpeg")
                || filename.endsWith(".png")
                || filename.endsWith(".webp")
                || filename.endsWith(".pdf");
        boolean allowedContentType = contentType != null && VOUCHER_CONTENT_TYPES.contains(contentType.toLowerCase(Locale.ROOT));
        if (!allowedExtension || !allowedContentType) {
            throw new BaseException("转账凭证仅支持 JPG、PNG、WebP 或 PDF");
        }
    }

    private byte[] readUploadBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new BaseException("读取转账凭证失败");
        }
    }

    private String sanitizeUploadFilename(String originalFilename, String defaultFilename) {
        String filename = StringUtils.hasText(originalFilename) ? originalFilename.trim() : defaultFilename;
        filename = filename.replace("\\", "/");
        int index = filename.lastIndexOf('/');
        return index >= 0 ? filename.substring(index + 1) : filename;
    }

    private void attachOrganizer(FileAsset asset, Long competitionId) {
        if (asset == null || competitionId == null) {
            return;
        }
        Competition competition = competitionMapper.selectById(competitionId);
        if (competition != null && !Objects.equals(asset.getOrganizerId(), competition.getOrganizerId())) {
            asset.setOrganizerId(competition.getOrganizerId());
            fileAssetMapper.updateById(asset);
        }
    }

    private String normalizeRequired(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new BaseException(message);
        }
        return value.trim();
    }

    private String normalizeNullable(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }

    private String generateTransferNo() {
        return "BT-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24).toUpperCase(Locale.ROOT);
    }

    private void writeEntryLog(String action, String targetId, String summary) {
        adminOperationLogMapper.insert(AdminOperationLog.builder()
                .adminUserId(BaseContext.getCurrentId())
                .action(action)
                .targetType(TARGET_ENTRY)
                .targetPublicId(targetId)
                .summary(summary)
                .createTime(LocalDateTime.now())
                .build());
    }
}
