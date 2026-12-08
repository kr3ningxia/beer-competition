package com.beercompetition.judging.scoring;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.beercompetition.common.exception.BaseException;
import com.beercompetition.mapper.RoundTableAdvanceTargetMapper;
import com.beercompetition.mapper.RoundTableEntryMapper;
import com.beercompetition.pojo.dto.CategoryAdvanceTarget;
import com.beercompetition.pojo.enums.RoundEntryStatus;
import com.beercompetition.pojo.po.BeerEntry;
import com.beercompetition.pojo.po.RoundTable;
import com.beercompetition.pojo.po.RoundTableAdvanceTarget;
import com.beercompetition.pojo.po.RoundTableEntry;
import com.beercompetition.pojo.po.ScoreRecord;
import com.beercompetition.pojo.vo.ScoreRoundCategoryVO;
import com.beercompetition.service.impl.round.RoundQuerySupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class ScoreRoundAdvancePolicy {

    private final RoundTableAdvanceTargetMapper targetMapper;
    private final RoundTableEntryMapper entryMapper;
    private final RoundQuerySupport roundQuerySupport;

    public Map<Long, Integer> targets(Long tableId) {
        return targetMapper.selectList(new LambdaQueryWrapper<RoundTableAdvanceTarget>()
                        .eq(RoundTableAdvanceTarget::getRoundTableId, tableId))
                .stream().collect(Collectors.toMap(RoundTableAdvanceTarget::getCategoryId,
                        RoundTableAdvanceTarget::getTargetCount));
    }

    public List<CategoryAdvanceTarget> readTargets(Long tableId) {
        return targets(tableId).entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(item -> new CategoryAdvanceTarget(item.getKey(), item.getValue())).toList();
    }

    public void saveTargets(Long tableId, List<CategoryAdvanceTarget> targets) {
        for (CategoryAdvanceTarget target : targets) {
            targetMapper.insert(RoundTableAdvanceTarget.builder().roundTableId(tableId)
                    .categoryId(target.categoryId()).targetCount(target.targetCount()).build());
        }
    }

    public List<ScoreRoundCategoryVO> categories(RoundTable table, Collection<BeerEntry> entries) {
        Map<Long, String> names = roundQuerySupport.listCategoryNames(table.getCompetitionId());
        Map<Long, Integer> targets = targets(table.getId());
        Map<Long, String> present = new LinkedHashMap<>();
        entries.forEach(entry -> present.put(entry.getCategoryId(),
                entry.getCategoryId() == null ? "未分组" : names.getOrDefault(entry.getCategoryId(), "未命名组别")));
        return Stream.concat(names.keySet().stream().filter(present::containsKey), present.keySet().stream()
                        .filter(id -> id == null || !names.containsKey(id)).sorted(Comparator.nullsLast(Long::compareTo)))
                .map(id -> new ScoreRoundCategoryVO(id, present.get(id), id == null ? null : targets.get(id)))
                .toList();
    }

    public int validateDraftTargets(String tableName, List<CategoryAdvanceTarget> targets, Collection<BeerEntry> entries) {
        Map<Long, Long> counts = categoryCounts(entries);
        Map<Long, Integer> unique = new HashMap<>();
        for (CategoryAdvanceTarget target : targets) {
            if (target == null || target.categoryId() == null || !counts.containsKey(target.categoryId()) || target.targetCount() == null
                    || target.targetCount() < 0 || unique.putIfAbsent(target.categoryId(), target.targetCount()) != null) {
                throw new BaseException(tableName + "的组别晋级名额无效");
            }
        }
        long total = unique.values().stream().mapToLong(Integer::longValue).sum();
        if (total > Integer.MAX_VALUE) {
            throw new BaseException(tableName + "的晋级数量超出范围");
        }
        return (int) total;
    }

    public void validateForPublish(RoundTable table, List<RoundTableEntry> entries) {
        Map<Long, Long> counts = categoryCounts(loadEntries(entries).values());
        if (counts.size() <= 1) {
            return;
        }
        Map<Long, Integer> targets = targets(table.getId());
        Map<Long, String> names = roundQuerySupport.listCategoryNames(table.getCompetitionId());
        for (Map.Entry<Long, Long> item : counts.entrySet()) {
            Long categoryId = item.getKey();
            if (categoryId == null) {
                throw new BaseException(table.getTableName() + "有酒款缺少参赛组别");
            }
            Integer target = targets.get(categoryId);
            String label = table.getTableName() + " · " + names.getOrDefault(categoryId, "未命名组别");
            if (target == null || target < 0) {
                throw new BaseException(label + "的晋级数量未填写");
            }
            if (target > item.getValue()) {
                throw new BaseException(label + "的晋级数量超过酒款数");
            }
        }
        int total = targets.values().stream().mapToInt(Integer::intValue).sum();
        if (!targets.keySet().equals(counts.keySet()) || total < 1 || !Objects.equals(table.getTargetCount(), total)) {
            throw new BaseException(table.getTableName() + "的组别晋级数量无效");
        }
    }

    public boolean validateEntryChange(RoundTable table, BeerEntry entry, boolean advanced, boolean addingEntry) {
        Map<Long, Integer> targets = targets(table.getId());
        if (targets.isEmpty()) {
            return false;
        }
        if (!advanced && !addingEntry) {
            return true;
        }
        Integer target = targets.get(entry.getCategoryId());
        if (target == null) {
            throw new BaseException("本桌未配置该组别的晋级名额");
        }
        if (!advanced) {
            return true;
        }
        List<RoundTableEntry> selected = entryMapper.selectList(new LambdaQueryWrapper<RoundTableEntry>()
                .eq(RoundTableEntry::getRoundTableId, table.getId())
                .eq(RoundTableEntry::getStatus, RoundEntryStatus.ADVANCED.name())
                .ne(RoundTableEntry::getBeerEntryId, entry.getId()));
        long used = loadEntries(selected).values().stream()
                .filter(item -> Objects.equals(item.getCategoryId(), entry.getCategoryId())).count();
        if (used >= target) {
            throw new BaseException(groupLimitMessage(table, entry.getCategoryId(), target));
        }
        return true;
    }

    public String quotaIssue(RoundTable table, List<RoundTableEntry> entries, Map<Long, ScoreRecord> scores) {
        List<RoundTableEntry> advanced = entries.stream().filter(item -> {
            ScoreRecord score = scores.get(item.getBeerEntryId());
            return score != null && Objects.equals(score.getAdvancedFlag(), 1);
        }).toList();
        Map<Long, Integer> targets = targets(table.getId());
        if (targets.isEmpty()) {
            int target = Objects.requireNonNullElse(table.getTargetCount(), 0);
            return advanced.size() > target ? "晋级数量不能超过目标数量 " + target : null;
        }
        for (Map.Entry<Long, Long> item : categoryCounts(loadEntries(advanced).values()).entrySet()) {
            int target = targets.getOrDefault(item.getKey(), 0);
            if (item.getValue() > target) {
                return groupLimitMessage(table, item.getKey(), target);
            }
        }
        return null;
    }

    public void validateQuota(RoundTable table, List<RoundTableEntry> entries, Map<Long, ScoreRecord> scores) {
        String issue = quotaIssue(table, entries, scores);
        if (issue != null) {
            throw new BaseException(issue);
        }
    }

    private Map<Long, BeerEntry> loadEntries(List<RoundTableEntry> entries) {
        return roundQuerySupport.loadEntries(entries.stream().map(RoundTableEntry::getBeerEntryId)
                .collect(Collectors.toSet()));
    }

    private Map<Long, Long> categoryCounts(Collection<BeerEntry> entries) {
        Map<Long, Long> counts = new HashMap<>();
        entries.forEach(entry -> counts.merge(entry.getCategoryId(), 1L, Long::sum));
        return counts;
    }

    private String groupLimitMessage(RoundTable table, Long categoryId, int target) {
        String name = categoryId == null ? "未分组"
                : roundQuerySupport.listCategoryNames(table.getCompetitionId()).getOrDefault(categoryId, "该组别");
        return name + "的晋级数量不能超过 " + target + " 款";
    }
}
