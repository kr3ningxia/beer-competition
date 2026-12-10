package com.beercompetition.competition.command;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.common.exception.ResourceNotFoundException;
import com.beercompetition.mapper.BeerEntryMapper;
import com.beercompetition.mapper.AdminOperationLogMapper;
import com.beercompetition.mapper.CompetitionRoundMapper;
import com.beercompetition.mapper.CompetitionMapper;
import com.beercompetition.mapper.CompetitionFeeTierMapper;
import com.beercompetition.pojo.dto.CompetitionBaseInfoUpdateRequest;
import com.beercompetition.pojo.dto.CompetitionFeeTierRequest;
import com.beercompetition.pojo.dto.CompetitionCreateRequest;
import com.beercompetition.pojo.dto.CompetitionRefundPolicyUpdateRequest;
import com.beercompetition.pojo.enums.BrewType;
import com.beercompetition.pojo.enums.CompetitionDeliveryMethod;
import com.beercompetition.pojo.enums.CompetitionStatus;
import com.beercompetition.pojo.enums.LogisticsVisibility;
import com.beercompetition.pojo.enums.RefundApprovalMode;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.AdminOperationLog;
import com.beercompetition.pojo.po.Competition;
import com.beercompetition.pojo.po.CompetitionRound;
import com.beercompetition.pojo.po.CompetitionFeeTier;
import com.beercompetition.pojo.vo.CompetitionDetailVO;
import com.beercompetition.pojo.vo.CompetitionVO;
import com.beercompetition.common.context.BaseContext;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.beercompetition.registration.payment.RegistrationPromotion;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.time.LocalDateTime;
import com.beercompetition.competition.command.CompetitionCommandService;
import com.beercompetition.competition.access.CompetitionAccessService;
import com.beercompetition.competition.query.CompetitionQueryService;

/**
 * 执行赛事主记录写操作，事务边界与原有接口保持一致。
 */
@Service
@RequiredArgsConstructor
public class CompetitionCommandServiceImpl implements CompetitionCommandService {

    private static final String DEFAULT_DELIVERY_METHOD = "BOTH";

    private static final String DEFAULT_LOGISTICS_VISIBILITY = "PAYMENT_CONFIRMED";

    private static final String LOG_TARGET_COMPETITION = "COMPETITION";

    private final CompetitionMapper competitionMapper;

    private final AdminOperationLogMapper adminOperationLogMapper;

    private final BeerEntryMapper beerEntryMapper;

    private final CompetitionRoundMapper competitionRoundMapper;

    private final ObjectMapper objectMapper;

    private final CompetitionQueryService competitionQueryService;

    private final CompetitionCreationService competitionCreationService;

    private final CompetitionFeeTierMapper competitionFeeTierMapper;

    private final CompetitionAccessService competitionAccessService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCompetition(Long id) {
        // 1) 查询比赛并确认当前阶段
        Competition competition = getCompetitionOrThrow(id);
        CompetitionStatus status = parseStatus(competition);
        if (status == CompetitionStatus.ARCHIVED) {
            throw new BaseException("比赛已归档");
        }

        // 2) 草稿且无业务数据时可移除；进入流程后保留台账并归档
        boolean hasBusinessData = hasEntries(id)
                || competitionRoundMapper.selectCount(new LambdaQueryWrapper<CompetitionRound>()
                .eq(CompetitionRound::getCompetitionId, id)) > 0;
        if (status == CompetitionStatus.DRAFT && !hasBusinessData) {
            competitionMapper.deleteById(id);
            return;
        }
        competition.setStatus(CompetitionStatus.ARCHIVED.name());
        competitionMapper.updateById(competition);
    }

    @Override
    @Transactional(rollbackFor = Exception.class, isolation = Isolation.READ_COMMITTED)
    public CompetitionDetailVO updateBaseInfo(Long id, CompetitionBaseInfoUpdateRequest request) {
        // 1) 参数规范化与阶段权限校验
        competitionAccessService.requireCompetitionAccess(id);
        Competition competition = competitionMapper.selectOne(new LambdaQueryWrapper<Competition>()
                .eq(Competition::getId, id).last("FOR UPDATE"));
        if (competition == null) {
            throw new ResourceNotFoundException("赛事不存在");
        }
        if (request.getFirstEntryFree() == null) {
            request.setFirstEntryFree(Integer.valueOf(1).equals(competition.getFirstEntryFree()));
        }
        if (request.getBuyQuantity() == null && request.getGiftQuantity() == null) {
            request.setBuyQuantity(competition.getBuyQuantity());
            request.setGiftQuantity(competition.getGiftQuantity());
        }
        RegistrationPromotion.validate(request.getFirstEntryFree(), request.getBuyQuantity(),
                request.getGiftQuantity(), request.getTierPricingEnabled(), request.getEntryFee());
        validateEarlyBirdConfig(request.getEarlyBirdFee(), request.getEarlyBirdDeadline(),
                request.getEntryFee(), request.getRegistrationStart(), request.getRegistrationDeadline());
        competitionCreationService.validateFeeTiers(request.getTierPricingEnabled(), request.getFeeTiers(), request.getEntryFee());
        assertBaseInfoEditable(competition, request);
        String nextCode = normalizeRequired(request.getCode(), "比赛编号不能为空");
        assertCompetitionCodeUnique(nextCode, id);

        // 2) 应用允许修改的基础字段
        competition.setName(normalizeRequired(request.getName(), "比赛名称不能为空"));
        competition.setCode(nextCode);
        if (StringUtils.hasText(request.getBrewType())) {
            competition.setBrewType(BrewType.of(request.getBrewType()).name());
        }
        competition.setCompetitionDate(request.getCompetitionDate());
        competition.setRegistrationStart(request.getRegistrationStart());
        competition.setRegistrationDeadline(request.getRegistrationDeadline());
        competition.setEntryFee(request.getEntryFee());
        competition.setEarlyBirdFee(request.getEarlyBirdFee());
        competition.setEarlyBirdDeadline(request.getEarlyBirdDeadline());
        competition.setTierPricingEnabled(Boolean.TRUE.equals(request.getTierPricingEnabled()) ? 1 : 0);
        competition.setFirstEntryFree(Boolean.TRUE.equals(request.getFirstEntryFree()) ? 1 : 0);
        competition.setBuyQuantity(request.getBuyQuantity() == null ? 0 : request.getBuyQuantity());
        competition.setGiftQuantity(request.getGiftQuantity() == null ? 0 : request.getGiftQuantity());
        competition.setDescription(normalizeRequired(request.getDescription(), "赛事简介不能为空"));
        competition.setRulesUrl(normalizeRulesUrl(request.getRulesUrl()));
        applyBaseInfoLogistics(competition, request);

        // 3) 更新比赛主记录
        try {
            competitionMapper.updateById(competition);
        } catch (DuplicateKeyException ex) {
            throw new BaseException("比赛编号已存在");
        }
        competitionCreationService.replaceFeeTiers(id, request.getTierPricingEnabled(), request.getFeeTiers(), request.getEntryFee());

        // 4) 重新计算配置检查并返回详情
        return competitionQueryService.getCompetitionDetail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CompetitionDetailVO updateRefundPolicy(Long id, CompetitionRefundPolicyUpdateRequest request) {
        Competition competition = getCompetitionOrThrow(id);
        LocalDateTime now = LocalDateTime.now();
        if (!isRefundPolicyEditable(competition, now)) {
            throw new BaseException("退款申请时间已截止，审批方式不能修改");
        }
        String oldMode = resolveRefundApprovalMode(competition).name();
        String newMode = RefundApprovalMode.of(request.getRefundApprovalMode()).name();
        if (Objects.equals(oldMode, newMode)) {
            return competitionQueryService.getCompetitionDetail(id);
        }
        competition.setRefundApprovalMode(newMode);
        competitionMapper.updateById(competition);
        writeRefundPolicyLog(competition.getId(), oldMode, newMode);
        return competitionQueryService.getCompetitionDetail(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setHomeFeaturedCompetition(Long competitionId) {
        // 1) 首页重点赛事属于平台运营动作，仅平台超级管理员可以设置
        competitionAccessService.requirePlatformSuperAdmin();
        Competition competition = null;
        if (competitionId != null) {
            competition = competitionMapper.selectById(competitionId);
            if (competition == null) {
                throw new ResourceNotFoundException("比赛不存在");
            }
            CompetitionStatus status = parseStatus(competition);
            if (status == CompetitionStatus.PUBLISHED
                    || status == CompetitionStatus.ARCHIVED
                    || status == CompetitionStatus.DRAFT) {
                throw new BaseException("已发布结果、已归档或草稿的比赛不能设为首页重点赛事");
            }
        }

        // 2) 首页主位同时只保留一场，先清空旧标记再写入新标记
        competitionMapper.update(null, new LambdaUpdateWrapper<Competition>()
                .set(Competition::getHomeFeatured, 0)
                .eq(Competition::getHomeFeatured, 1));
        if (competition != null) {
            competitionMapper.update(null, new LambdaUpdateWrapper<Competition>()
                    .set(Competition::getHomeFeatured, 1)
                    .eq(Competition::getId, competitionId));
        }

        // 3) 记录操作日志，便于追溯首页主位调整
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", "设置首页重点赛事");
        payload.put("competitionId", competitionId);
        payload.put("competitionName", competition == null ? null : competition.getName());
        adminOperationLogMapper.insert(AdminOperationLog.builder()
                .adminUserId(BaseContext.getCurrentId())
                .organizerId(competition == null ? null : competition.getOrganizerId())
                .competitionId(competitionId)
                .action("COMPETITION_HOME_FEATURED_UPDATE")
                .targetType(LOG_TARGET_COMPETITION)
                .targetPublicId(competitionId == null ? null : String.valueOf(competitionId))
                .summary(writeObjectJson(payload, "保存首页重点赛事操作日志失败"))
                .createTime(LocalDateTime.now())
                .build());
    }

    private void validateEarlyBirdConfig(BigDecimal earlyBirdFee,
                                         LocalDateTime earlyBirdDeadline,
                                         BigDecimal entryFee,
                                         LocalDateTime registrationStart,
                                         LocalDateTime registrationDeadline) {
        if ((earlyBirdFee == null) != (earlyBirdDeadline == null)) {
            throw new BaseException("早鸟价和早鸟价截止时间需要同时填写");
        }
        if (earlyBirdFee == null) {
            return;
        }
        if (entryFee == null) {
            throw new BaseException("报名费不能为空");
        }
        if (earlyBirdFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new BaseException("早鸟价不能小于 0");
        }
        if (earlyBirdFee.compareTo(entryFee) > 0) {
            throw new BaseException("早鸟价不能高于报名费");
        }
        if (registrationStart != null && !earlyBirdDeadline.isAfter(registrationStart)) {
            throw new BaseException("早鸟价截止时间必须晚于报名开始时间");
        }
        if (registrationDeadline != null && earlyBirdDeadline.isAfter(registrationDeadline)) {
            throw new BaseException("早鸟价截止时间不能晚于报名截止时间");
        }
    }

    private String normalizeRulesUrl(String value) {
        String normalized = normalizeNullable(value);
        if (normalized == null) {
            return null;
        }
        if (!(normalized.startsWith("http://") || normalized.startsWith("https://"))) {
            throw new BaseException("参赛细则链接必须以 http:// 或 https:// 开头");
        }
        if (normalized.length() > 500) {
            throw new BaseException("参赛细则链接不能超过 500 个字符");
        }
        return normalized;
    }

    private void applyBaseInfoLogistics(Competition competition, CompetitionBaseInfoUpdateRequest request) {
        competition.setDeliveryMethod(normalizeDeliveryMethod(request.getDeliveryMethod()));
        competition.setSampleArrivalStart(request.getSampleArrivalStart());
        competition.setSampleArrivalDeadline(request.getSampleArrivalDeadline());
        competition.setSampleQuantityNote(normalizeNullable(request.getSampleQuantityNote()));
        competition.setDeliveryRecipient(normalizeNullable(request.getDeliveryRecipient()));
        competition.setDeliveryPhone(normalizeNullable(request.getDeliveryPhone()));
        competition.setDeliveryAddress(normalizeNullable(request.getDeliveryAddress()));
        competition.setDeliveryNote(normalizeNullable(request.getDeliveryNote()));
        competition.setLogisticsVisibility(normalizeLogisticsVisibility(request.getLogisticsVisibility()));
        validateLogisticsTime(competition);
    }

    private String normalizeDeliveryMethod(String deliveryMethod) {
        String normalized = normalizeNullable(deliveryMethod);
        if (!StringUtils.hasText(normalized)) {
            return DEFAULT_DELIVERY_METHOD;
        }
        try {
            return CompetitionDeliveryMethod.valueOf(normalized.toUpperCase()).name();
        } catch (IllegalArgumentException ex) {
            throw new BaseException("送样方式不正确");
        }
    }

    private String normalizeLogisticsVisibility(String logisticsVisibility) {
        String normalized = normalizeNullable(logisticsVisibility);
        if (!StringUtils.hasText(normalized)) {
            return DEFAULT_LOGISTICS_VISIBILITY;
        }
        try {
            return LogisticsVisibility.valueOf(normalized.toUpperCase()).name();
        } catch (IllegalArgumentException ex) {
            throw new BaseException("送样地址展示规则不正确");
        }
    }

    private void validateLogisticsTime(Competition competition) {
        if (competition.getSampleArrivalStart() != null
                && competition.getSampleArrivalDeadline() != null
                && !competition.getSampleArrivalDeadline().isAfter(competition.getSampleArrivalStart())) {
            throw new BaseException("送达截止时间必须晚于送达开始时间");
        }
    }

    private RefundApprovalMode resolveRefundApprovalMode(Competition competition) {
        return RefundApprovalMode.of(competition == null ? null : competition.getRefundApprovalMode());
    }

    private boolean isRefundPolicyEditable(Competition competition, LocalDateTime now) {
        if (competition == null || parseStatus(competition) == CompetitionStatus.ARCHIVED
                || competition.getRegistrationDeadline() == null) {
            return false;
        }
        return !now.isAfter(competition.getRegistrationDeadline());
    }

    private void assertBaseInfoEditable(Competition competition, CompetitionBaseInfoUpdateRequest request) {
        CompetitionStatus status = parseStatus(competition);
        if (status == CompetitionStatus.DRAFT) {
            return;
        }
        if (status != CompetitionStatus.REGISTRATION_OPEN && status != CompetitionStatus.REGISTRATION_CLOSED) {
            if (onlyDescriptionChangedOrUnchanged(competition, request)) {
                return;
            }
            throw new BaseException("当前阶段基础信息已锁定");
        }
        if (!Objects.equals(competition.getName(), request.getName())
                || !Objects.equals(competition.getCode(), request.getCode())
                || !Objects.equals(competition.getRegistrationStart(), request.getRegistrationStart())) {
            throw new BaseException("报名已开放，仅允许修改比赛日期、报名截止时间、费用、简介和送样信息");
        }
        if (hasEntries(competition.getId()) && pricingChanged(competition, request)) {
            throw new BaseException("已有报名酒款，报名费用规则已锁定");
        }
    }

    private boolean pricingChanged(Competition competition, CompetitionBaseInfoUpdateRequest request) {
        if (Integer.valueOf(1).equals(competition.getFirstEntryFree()) != Boolean.TRUE.equals(request.getFirstEntryFree())
                || RegistrationPromotion.quantity(competition.getBuyQuantity()) != RegistrationPromotion.quantity(request.getBuyQuantity())
                || RegistrationPromotion.quantity(competition.getGiftQuantity()) != RegistrationPromotion.quantity(request.getGiftQuantity())
                || !compareBigDecimal(competition.getEntryFee(), request.getEntryFee())
                || !compareBigDecimal(competition.getEarlyBirdFee(), request.getEarlyBirdFee())
                || !Objects.equals(competition.getEarlyBirdDeadline(), request.getEarlyBirdDeadline())
                || !Objects.equals(Integer.valueOf(1).equals(competition.getTierPricingEnabled()), Boolean.TRUE.equals(request.getTierPricingEnabled()))) {
            return true;
        }
        List<CompetitionFeeTier> current = competitionFeeTierMapper.selectList(new LambdaQueryWrapper<CompetitionFeeTier>()
                .eq(CompetitionFeeTier::getCompetitionId, competition.getId()).eq(CompetitionFeeTier::getEnabled, 1)
                .orderByAsc(CompetitionFeeTier::getStartQuantity));
        var requested = request.getFeeTiers() == null ? java.util.List.<com.beercompetition.pojo.dto.CompetitionFeeTierRequest>of() : request.getFeeTiers();
        if (current.size() != requested.size()) return true;
        for (int i = 0; i < current.size(); i++) {
            if (!Objects.equals(current.get(i).getStartQuantity(), requested.get(i).getStartQuantity())
                    || !compareBigDecimal(resolveTierPrice(current.get(i), competition.getEntryFee()),
                            resolveTierPrice(requested.get(i), competition.getEntryFee()))) return true;
        }
        return false;
    }

    private BigDecimal resolveTierPrice(CompetitionFeeTier tier, BigDecimal entryFee) {
        if (tier == null) {
            return null;
        }
        if (tier.getTierPrice() != null) {
            return tier.getTierPrice();
        }
        if (tier.getDiscountRate() == null || entryFee == null) {
            return null;
        }
        return entryFee.multiply(tier.getDiscountRate()).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal resolveTierPrice(CompetitionFeeTierRequest tier, BigDecimal entryFee) {
        if (tier == null) {
            return null;
        }
        if (tier.getPrice() != null) {
            return tier.getPrice().setScale(2, RoundingMode.HALF_UP);
        }
        if (tier.getDiscountRate() == null || entryFee == null) {
            return null;
        }
        return entryFee.multiply(tier.getDiscountRate()).setScale(2, RoundingMode.HALF_UP);
    }

    private boolean onlyDescriptionChangedOrUnchanged(Competition competition, CompetitionBaseInfoUpdateRequest request) {        return Objects.equals(competition.getName(), request.getName())
                && Objects.equals(competition.getCode(), request.getCode())
                && brewTypeUnchanged(competition, request.getBrewType())
                && Objects.equals(competition.getCompetitionDate(), request.getCompetitionDate())
                && Objects.equals(competition.getRegistrationStart(), request.getRegistrationStart())
                && Objects.equals(competition.getRegistrationDeadline(), request.getRegistrationDeadline())
                && compareBigDecimal(competition.getEntryFee(), request.getEntryFee())
                && compareBigDecimal(competition.getEarlyBirdFee(), request.getEarlyBirdFee())
                && Objects.equals(competition.getEarlyBirdDeadline(), request.getEarlyBirdDeadline())
                && Objects.equals(Integer.valueOf(1).equals(competition.getTierPricingEnabled()), Boolean.TRUE.equals(request.getTierPricingEnabled()))
                && Objects.equals(competition.getDeliveryMethod(), normalizeDeliveryMethod(request.getDeliveryMethod()))
                && Objects.equals(competition.getSampleArrivalStart(), request.getSampleArrivalStart())
                && Objects.equals(competition.getSampleArrivalDeadline(), request.getSampleArrivalDeadline())
                && Objects.equals(competition.getSampleQuantityNote(), normalizeNullable(request.getSampleQuantityNote()))
                && Objects.equals(competition.getDeliveryRecipient(), normalizeNullable(request.getDeliveryRecipient()))
                && Objects.equals(competition.getDeliveryPhone(), normalizeNullable(request.getDeliveryPhone()))
                && Objects.equals(competition.getDeliveryAddress(), normalizeNullable(request.getDeliveryAddress()))
                && Objects.equals(competition.getDeliveryNote(), normalizeNullable(request.getDeliveryNote()))
                && Objects.equals(competition.getLogisticsVisibility(), normalizeLogisticsVisibility(request.getLogisticsVisibility()));
    }

    private boolean brewTypeUnchanged(Competition competition, String value) {
        return !StringUtils.hasText(value)
                || Objects.equals(competition.getBrewType(), BrewType.of(value).name());
    }

    private boolean compareBigDecimal(BigDecimal left, BigDecimal right) {
        if (left == null || right == null) {
            return left == right;
        }
        return left.compareTo(right) == 0;
    }

    private void writeRefundPolicyLog(Long competitionId, String oldMode, String newMode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("action", "修改退款审批方式");
        payload.put("oldMode", oldMode);
        payload.put("newMode", newMode);
        adminOperationLogMapper.insert(AdminOperationLog.builder()
                .adminUserId(BaseContext.getCurrentId())
                .organizerId(competitionMapper.selectById(competitionId).getOrganizerId())
                .competitionId(competitionId)
                .action("COMPETITION_REFUND_POLICY_UPDATE")
                .targetType(LOG_TARGET_COMPETITION)
                .targetPublicId(String.valueOf(competitionId))
                .summary(writeObjectJson(payload, "保存退款规则操作日志失败"))
                .createTime(LocalDateTime.now())
                .build());
    }

    private String writeObjectJson(Object payload, String errorMessage) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new BaseException(errorMessage);
        }
    }

    private void assertCompetitionCodeUnique(String code, Long currentId) {
        if (competitionMapper.countByCodeIncludingDeleted(code, currentId) > 0) {
            throw new BaseException("比赛编号已存在");
        }
    }

    private Competition getCompetitionOrThrow(Long id) {
        competitionAccessService.requireCompetitionAccess(id);
        Competition competition = competitionMapper.selectById(id);
        if (competition == null) {
            throw new ResourceNotFoundException("比赛不存在");
        }
        return competition;
    }

    private CompetitionStatus parseStatus(Competition competition) {
        try {
            return CompetitionStatus.valueOf(competition.getStatus());
        } catch (IllegalArgumentException ex) {
            throw new BaseException("比赛状态不合法：" + competition.getStatus());
        }
    }

    private boolean hasEntries(Long competitionId) {
        return beerEntryMapper.selectCount(new LambdaQueryWrapper<BeerEntry>()
                .eq(BeerEntry::getCompetitionId, competitionId)) > 0;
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

    @Override
    public CompetitionVO createCompetition(CompetitionCreateRequest request) {
        return competitionCreationService.createCompetition(request);
    }
}
