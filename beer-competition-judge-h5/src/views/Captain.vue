<template>
  <main class="app-shell">
    <section :class="['top-panel', 'captain-top', { 'detail-top': uuid }]">
      <div class="captain-head">
        <div class="captain-head-main">
          <button v-if="uuid" class="back-link" type="button" @click="$router.push('/captain')">返回本桌</button>
          <h1 class="page-title">{{ uuid ? displayShortCode(entry) : `${me?.tableName || 'A 桌'}评分汇总` }}</h1>
        </div>
        <div class="captain-stats">
          <div>
            <span>已确认</span>
            <strong>{{ initialBoardLoading ? '- / -' : `${finalizedCount} / ${boardEntries.length}` }}</strong>
          </div>
          <div v-if="!isFeedbackOnlyCompetition">
            <span>已选晋级</span>
            <strong>{{ initialBoardLoading ? '- / -' : `${activeAdvanceCount} / ${activeAdvanceTarget}` }}</strong>
          </div>
          <div>
            <span>同桌确认</span>
            <strong>{{ initialBoardLoading ? '- / -' : confirmationProgressText }}</strong>
          </div>
        </div>
      </div>
    </section>

    <template v-if="!uuid">
      <section :class="['card', 'captain-check-card', { ready: tableReadyForReview }]">
        <div class="split">
          <h2 class="section-title compact">{{ captainSummaryTitle }}</h2>
          <span :class="['pill', tableReadyForReview ? 'status-ok' : 'status-warn']">{{ tableReviewProgressText }}</span>
        </div>
        <div v-if="captainSummaryBadges.length" class="check-blockers">
          <span v-for="item in captainSummaryBadges" :key="item">{{ item }}</span>
        </div>
        <button
          v-if="tableSubmitted"
          class="button secondary full check-action"
          type="button"
          @click="reopenDialogOpen = true"
        >
          修改本桌结果
        </button>
        <button
          v-else-if="captainSummaryState !== 'ready-review'"
          :class="['button', summaryActionPrimary ? 'primary' : 'secondary', 'full', 'check-action']"
          type="button"
          :disabled="!canOpenNextAction"
          @click="openNextAction"
        >
          {{ captainSummaryActionLabel }}
        </button>
        <button
          v-else-if="canSubmitTable"
          class="button primary full check-action"
          type="button"
          @click="submitTable"
        >
          {{ submittingTable ? '提交中...' : '提交本桌结果' }}
        </button>
        <button
          v-else
          class="button secondary full check-action"
          type="button"
          disabled
        >
          {{ tableReviewStateText }}
        </button>
        <p v-if="message" class="message">{{ message }}</p>
      </section>

      <section class="card">
        <div class="split">
          <h2 class="section-title compact">本轮任务</h2>
          <span class="pill status-warn">{{ board?.competition?.flightName }}</span>
        </div>
        <ScoreCategoryTabs :categories="groups" :active-key="activeCategoryKey" @select="selectCategory" />
        <div class="board-list">
          <article v-for="entry in visibleEntries" :key="entry.uuid" class="board-row">
            <button class="board-entry-main" type="button" @click="$router.push(`/captain/${entry.uuid}`)">
              <span>
                <strong>{{ displayShortCode(entry) }}</strong>
                <small>{{ entry.categoryName }} · {{ styleDisplayName(entry) }}</small>
              </span>
              <em :class="['pill', boardEntryStatusClass(entry)]">
                {{ boardEntryStatusText(entry) }}
              </em>
            </button>
            <div v-if="canModifyFinalOpinion(entry) || !isFeedbackOnlyCompetition" class="board-row-footer">
              <span v-if="!isFeedbackOnlyCompetition" :class="['advance-check', { disabled: !entry.finalized }]">
                {{ entry.advanced ? '已加入晋级名单' : '晋级候选' }}
              </span>
              <button
                v-if="canModifyFinalOpinion(entry)"
                class="board-modify-button"
                type="button"
                @click="$router.push(`/captain/${entry.uuid}`)"
              >
                修改
              </button>
            </div>
          </article>
        </div>
      </section>
    </template>

    <template v-else>
      <section class="card">
        <div v-if="entry" class="entry-summary">
          <span>{{ entry.categoryName }}</span>
          <strong>{{ styleDisplayName(entry) }} · {{ formatAbvWithUnit(entry.abv) }}</strong>
        </div>
        <div v-if="entry?.styleCategoryName || entry?.styleDescription" class="style-reference">
          <button
            class="style-reference-row"
            type="button"
            :aria-expanded="styleDetailOpen"
            @click="openStyleDetail"
          >
            <span>风格分类</span>
            <strong>{{ styleCategoryText(entry) }}</strong>
            <svg viewBox="0 0 24 24" aria-hidden="true">
              <path d="m9 18 6-6-6-6" />
            </svg>
          </button>
        </div>

        <div v-if="visibleExtraFields(entry).length" class="entry-extra-list">
          <div
            v-for="field in visibleExtraFields(entry)"
            :key="field.key"
            :class="['entry-extra-row', { expanded: isExtraExpanded(field.key) }]"
          >
            <span>{{ field.label }}</span>
            <div class="entry-extra-value">
              <strong
                :ref="(el) => setExtraValueRef(field.key, el)"
                :class="{ clamped: !isExtraExpanded(field.key) }"
              >{{ field.value }}</strong>
              <button
                v-if="overflowExtraKeys.has(field.key)"
                class="entry-extra-toggle"
                type="button"
                :aria-expanded="isExtraExpanded(field.key)"
                :aria-label="isExtraExpanded(field.key) ? '收起' : '展开'"
                @click="toggleExtra(field.key)"
              >
                <svg viewBox="0 0 24 24" aria-hidden="true">
                  <path d="m9 18 6-6-6-6" />
                </svg>
              </button>
            </div>
          </div>
        </div>

        <div v-if="!myScoreSubmitted" class="captain-alert">
          你还没有提交这款酒的专业评分。
          <button type="button" @click="$router.push(`/score/${uuid}`)">去填写</button>
        </div>
        <div class="member-list">
          <article v-for="score in normalScores" :key="score.id" class="member-card">
            <div class="split">
              <div>
                <h3>{{ score.judgeName }}</h3>
              </div>
              <div class="member-score">
                <strong>{{ score.totalScore }} 分</strong>
              </div>
            </div>
            <div class="dimension-notes">
              <div v-for="dim in score.dimensions" :key="dim.key" :class="{ wide: dim.checkbox }">
                <span>{{ dim.label }}</span>
                <div v-if="dim.checkbox" class="peer-check-value">
                  <strong v-if="dim.scored">{{ dim.score }}/{{ dim.maxScore }}</strong>
                  <div class="peer-option-tags">
                    <span v-for="option in dim.selectedOptions || []" :key="option">{{ option }}</span>
                    <span v-if="!(dim.selectedOptions || []).length" class="empty">未选择</span>
                  </div>
                </div>
                <strong v-else>{{ peerDimensionText(dim) }}</strong>
              </div>
            </div>
            <div v-if="score.comments" class="member-comment-block">
              <button
                class="comment-toggle"
                type="button"
                :aria-expanded="isCommentExpanded(score.id)"
                @click="toggleComment(score.id)"
              >
                <span>{{ commentSummary(score.comments) }}</span>
                <strong>{{ isCommentExpanded(score.id) ? '收起' : '展开' }}</strong>
              </button>
              <div v-if="isCommentExpanded(score.id)" class="member-comment-list">
                <p v-for="(line, index) in commentLines(score.comments)" :key="`${index}-${line}`" class="member-comment">{{ line }}</p>
              </div>
            </div>
          </article>
        </div>
      </section>

      <section class="card final-card">
        <div class="final-head">
          <h2 class="section-title compact">本桌最终意见</h2>
          <span class="final-count">{{ finalCountText }}</span>
        </div>
        <div v-if="scoreStats" class="score-reference-grid">
          <button type="button" :disabled="tableLocked" @click="fillConsensusScore(scoreStats.average)">
            <span>平均</span>
            <strong>{{ scoreStats.average }}</strong>
          </button>
          <button type="button" :disabled="tableLocked" @click="fillConsensusScore(scoreStats.highest)">
            <span>最高</span>
            <strong>{{ scoreStats.highest }}</strong>
          </button>
          <button type="button" :disabled="tableLocked" @click="fillConsensusScore(scoreStats.lowest)">
            <span>最低</span>
            <strong>{{ scoreStats.lowest }}</strong>
          </button>
        </div>
        <label class="field score-field">
          共识分
          <input v-model="form.consensusScore" class="input" type="number" inputmode="numeric" min="1" :max="captainScoreMax" step="1" :disabled="tableLocked" />
        </label>
        <label class="field">
          综合评语
          <span class="field-count">{{ finalCommentLength }} / {{ minFinalCommentLength }} 字</span>
          <textarea
            v-model.trim="form.comments"
            class="textarea"
            :disabled="tableLocked"
            :placeholder="finalCommentPlaceholder"
          />
        </label>
        <label v-if="!isFeedbackOnlyCompetition" :class="['advance-line', 'final-advance', { active: form.advanced }]">
          <input :checked="form.advanced" type="checkbox" :disabled="tableLocked || (detailCategory?.targetCount === 0 && !form.advanced)" @change="handleAdvanceToggle" />
          <span>加入晋级名单</span>
        </label>
        <button class="button primary full" type="button" :disabled="!canFinalize" @click="submitFinal">
          {{ finalButtonText }}
        </button>
        <p v-if="finalizeHint && !message" class="submit-hint">{{ finalizeHint }}</p>
        <p v-if="message" class="message">{{ message }}</p>
      </section>
    </template>

    <section v-if="advanceLimitDialogOpen" class="advance-limit-overlay" role="dialog" aria-modal="true" aria-labelledby="advance-limit-title">
      <div class="advance-limit-dialog">
        <h2 id="advance-limit-title">晋级名额已满</h2>
        <p>{{ detailCategory?.targetCount != null ? detailCategory.categoryName : '本桌' }}已选 {{ activeAdvanceCount }} / {{ activeAdvanceTarget }} 款。</p>
        <button class="button primary full" type="button" @click="advanceLimitDialogOpen = false">知道了</button>
      </div>
    </section>

    <section v-if="reopenDialogOpen" class="advance-limit-overlay" role="dialog" aria-modal="true" aria-labelledby="reopen-result-title">
      <div class="advance-limit-dialog reopen-result-dialog">
        <h2 id="reopen-result-title">修改本桌结果？</h2>
        <p>原有同桌确认将失效，修改后需要重新确认。</p>
        <div class="reopen-dialog-actions">
          <button class="button secondary" type="button" :disabled="reopening" @click="reopenDialogOpen = false">取消</button>
          <button class="button primary" type="button" :disabled="reopening" @click="confirmReopenTable">
            {{ reopening ? '处理中...' : '继续修改' }}
          </button>
        </div>
      </div>
    </section>

    <StyleDetailDialog :open="styleDetailOpen" :entry="entry" @close="closeStyleDetail" />

    <JudgeBottomNav :role="me?.role || 'CAPTAIN'" />
  </main>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  fetchCaptainBoard,
  fetchCompetitions,
  fetchEntry,
  fetchMe,
  fetchScoreConfig,
  fetchTableScores,
  finalizeTableScore,
  reopenScoreRoundTable,
  submitScoreRoundTable,
} from '@/api/judge'
import JudgeBottomNav from '@/components/JudgeBottomNav.vue'
import ScoreCategoryTabs from '@/components/ScoreCategoryTabs.vue'
import { scoreCategoryKey, useScoreRoundCategories } from '@/utils/scoreRoundCategories'
import StyleDetailDialog from '@/components/StyleDetailDialog.vue'
import { clearDraft, draftKey, readDraft, writeDraft } from '@/utils/draftCache'
import { formatAbvWithUnit } from '@/utils/formatters'
import { isRankingTaskType, selectCurrentTask } from '@/utils/judgeTasks'

const route = useRoute()
const router = useRouter()
const uuid = computed(() => route.params.uuid ? String(route.params.uuid).toUpperCase() : '')
const me = ref(null)
const board = ref(null)
const entry = ref(null)
const tableScores = ref([])
const captainConfig = ref(null)
const advancedUuids = ref([])
const expandedCommentIds = ref(new Set())
const message = ref('')
const loadingBoard = ref(false)
const advanceLimitDialogOpen = ref(false)
const reopenDialogOpen = ref(false)
const reopening = ref(false)
const submittingTable = ref(false)
const styleDetailOpen = ref(false)
const expandedExtraKeys = ref(new Set())
const overflowExtraKeys = ref(new Set())
const extraValueRefs = new Map()
let draftTimer = null
let draftReady = false
let captainDraftKey = ''
const form = reactive({
  consensusScore: '',
  comments: '',
  advanced: false,
})

const boardEntries = computed(() => board.value?.entries || [])
const isFeedbackOnlyCompetition = computed(() => board.value?.competition?.competitionType === 'FEEDBACK_ONLY')
const normalScores = computed(() => tableScores.value.filter((score) => !score.finalFlag))
const peerScores = computed(() => normalScores.value.filter((score) => !score.mine))
const finalScore = computed(() => tableScores.value.find((score) => score.finalFlag) || null)
const myPersonalScore = computed(() => normalScores.value.find((score) => score.mine) || null)
const myScoreSubmitted = computed(() => Boolean(myPersonalScore.value || entry.value?.scored))
const finalizedCount = computed(() => boardEntries.value.filter((item) => item.finalized).length)
const unfinalizedCount = computed(() => Math.max(0, boardEntries.value.length - finalizedCount.value))
const myPendingScoreCount = computed(() => boardEntries.value.filter((item) => !item.scored).length)
const readyFinalizeEntries = computed(() => boardEntries.value.filter((item) => readyForFinalize(item)))
const readyFinalizeCount = computed(() => readyFinalizeEntries.value.length)
const pendingTableScoreCount = computed(() => boardEntries.value.reduce((sum, item) => sum + entryMissingScoreCount(item), 0))
const initialBoardLoading = computed(() => loadingBoard.value && !board.value)
const scoreConfirmation = computed(() => board.value?.scoreConfirmation || board.value?.roundTable?.scoreConfirmation || null)
const confirmationConfirmedCount = computed(() => Number(scoreConfirmation.value?.confirmedCount ?? board.value?.roundTable?.confirmationConfirmedCount ?? 0))
const confirmationRequiredCount = computed(() => Number(scoreConfirmation.value?.requiredCount ?? board.value?.roundTable?.confirmationRequiredCount ?? 0))
const confirmationReady = computed(() => Boolean(scoreConfirmation.value?.overrideFlag || board.value?.roundTable?.confirmationOverrideFlag || confirmationConfirmedCount.value >= confirmationRequiredCount.value))
const confirmationProgressText = computed(() => `${confirmationConfirmedCount.value} / ${confirmationRequiredCount.value}`)
const advanceTargetCount = computed(() => Number(board.value?.roundTable?.targetCount || 0) || '-')
const numericAdvanceTarget = computed(() => Number(board.value?.roundTable?.targetCount || 0))
const { groups, activeCategory, activeCategoryKey, visibleEntries, selectCategory } = useScoreRoundCategories({
  judgeId: () => me.value?.id,
  tableId: () => board.value?.roundTable?.roundTableId ?? board.value?.competition?.roundTableId,
  categories: () => board.value?.roundTable?.scoreCategories,
  entries: boardEntries,
})
const detailCategory = computed(() => groups.value.find((group) => (
  scoreCategoryKey(group.categoryId) === scoreCategoryKey(entry.value?.categoryId)
)))
const quotaCategory = computed(() => uuid.value ? detailCategory.value : activeCategory.value)
const activeAdvanceTarget = computed(() => quotaCategory.value?.targetCount ?? advanceTargetCount.value)

function categoryAdvanceCount(categoryId) {
  const key = scoreCategoryKey(categoryId)
  return boardEntries.value.filter((item) => item.advanced && scoreCategoryKey(item.categoryId) === key).length
}

const activeAdvanceCount = computed(() => quotaCategory.value?.targetCount != null
  ? categoryAdvanceCount(quotaCategory.value.categoryId)
  : advancedUuids.value.length)
const currentEntryAlreadyAdvanced = computed(() => advancedUuids.value.includes(uuid.value))
const advanceLimitReached = computed(() => (
  activeAdvanceTarget.value !== '-'
  && activeAdvanceCount.value >= activeAdvanceTarget.value
  && !currentEntryAlreadyAdvanced.value
))
const overQuotaCategory = computed(() => groups.value.find((group) => group.targetCount != null
  && categoryAdvanceCount(group.categoryId) > group.targetCount))
const tableOverQuota = computed(() => Boolean(overQuotaCategory.value)
  || (numericAdvanceTarget.value > 0 && advancedUuids.value.length > numericAdvanceTarget.value))
const tableReadyForReview = computed(() => {
  if (!boardEntries.value.length) return false
  if (isFeedbackOnlyCompetition.value) return finalizedCount.value === boardEntries.value.length
  return finalizedCount.value === boardEntries.value.length && !tableOverQuota.value
})
const tableReviewProgressText = computed(() => (
  isFeedbackOnlyCompetition.value
    ? `${finalizedCount.value} / ${boardEntries.value.length}`
    : `${advancedUuids.value.length} / ${advanceTargetCount.value}`
))
const captainSummaryState = computed(() => {
  if (initialBoardLoading.value) return 'loading'
  if (!boardEntries.value.length) return 'empty'
  if (tableReadyForReview.value) return 'ready-review'
  if (finalizedCount.value === boardEntries.value.length) return 'advance-check'
  if (readyFinalizeCount.value > 0 && myPendingScoreCount.value > 0) return 'mixed-todos'
  if (readyFinalizeCount.value > 0) return 'ready-finalize'
  if (myPendingScoreCount.value > 0) return 'need-score'
  return 'waiting-peer'
})
const captainSummaryTitle = computed(() => {
  if (captainSummaryState.value === 'loading') return '正在载入本桌任务'
  if (tableSubmitted.value) return '本桌结果已提交'
  if (captainSummaryState.value === 'ready-review') return '等待同桌确认'
  if (captainSummaryState.value === 'advance-check') return isFeedbackOnlyCompetition.value ? '诊断意见待核对' : '晋级名单待核对'
  if (captainSummaryState.value === 'mixed-todos') return '处理本桌待办'
  if (captainSummaryState.value === 'ready-finalize') return '有酒款待汇总'
  if (captainSummaryState.value === 'waiting-peer') return '等待同桌评分完成'
  if (captainSummaryState.value === 'need-score') return '先完成个人评分'
  return '本桌汇总未完成'
})
const captainSummaryBadges = computed(() => {
  if (captainSummaryState.value === 'loading') return ['同步中']
  if (!boardEntries.value.length) return ['本桌未分配酒款']
  if (captainSummaryState.value === 'waiting-peer') {
    return [
      `还差 ${pendingTableScoreCount.value} 份评分`,
      `待汇总 ${unfinalizedCount.value} 款`,
    ]
  }
  if (captainSummaryState.value === 'need-score') {
    return [
      `待我评分 ${myPendingScoreCount.value} 款`,
      `还差 ${pendingTableScoreCount.value} 份评分`,
    ]
  }
  if (captainSummaryState.value === 'ready-finalize') {
    return [
      `可汇总 ${readyFinalizeCount.value} 款`,
      `待汇总 ${unfinalizedCount.value} 款`,
    ]
  }
  if (captainSummaryState.value === 'mixed-todos') {
    return [
      `可汇总 ${readyFinalizeCount.value} 款`,
      `待我评分 ${myPendingScoreCount.value} 款`,
    ]
  }
  const badges = [
    `待汇总 ${unfinalizedCount.value} 款`,
  ]
  if (!isFeedbackOnlyCompetition.value && tableOverQuota.value) {
    const group = overQuotaCategory.value
    badges.push(group
      ? `${group.categoryName}晋级超过 ${group.targetCount} 款`
      : `本桌晋级超过 ${numericAdvanceTarget.value} 款`)
  }
  return badges
})
const nextActionEntry = computed(() => (
  visibleEntries.value.find(readyForFinalize)
  || readyFinalizeEntries.value[0]
  || boardEntries.value.find((item) => !item.finalized)
  || boardEntries.value.find((item) => item.advanced)
  || boardEntries.value[0]
))
const captainSummaryActionLabel = computed(() => {
  if (captainSummaryState.value === 'loading') return '请稍候'
  if (captainSummaryState.value === 'ready-review') return '核对本桌结果'
  if (captainSummaryState.value === 'advance-check') return isFeedbackOnlyCompetition.value ? '核对诊断意见' : '核对晋级名单'
  if (captainSummaryState.value === 'mixed-todos') return '处理可汇总酒款'
  if (captainSummaryState.value === 'ready-finalize') return '处理可汇总酒款'
  if (captainSummaryState.value === 'need-score') return '去扫码评分'
  if (captainSummaryState.value === 'waiting-peer') return '看酒款进度'
  return '返回扫码'
})
const summaryActionPrimary = computed(() => (
  captainSummaryState.value === 'ready-finalize'
  || captainSummaryState.value === 'mixed-todos'
  || captainSummaryState.value === 'need-score'
  || captainSummaryState.value === 'ready-review'
  || captainSummaryState.value === 'advance-check'
))
const canOpenNextAction = computed(() => (
  captainSummaryState.value !== 'loading'
  && (captainSummaryState.value === 'need-score'
  || captainSummaryState.value === 'mixed-todos'
  || captainSummaryState.value === 'empty'
  || Boolean(nextActionEntry.value?.uuid))
))
const currentBoardEntry = computed(() => boardEntries.value.find((item) => item.uuid === uuid.value) || null)
const tableSubmitted = computed(() => board.value?.roundTable?.status === 'SUBMITTED')
const tableLocked = computed(() => ['SUBMITTED', 'LOCKED'].includes(board.value?.roundTable?.status))
const canSubmitTable = computed(() => (
  tableReadyForReview.value
  && confirmationReady.value
  && Boolean(board.value?.roundTable?.canSubmitTableScore)
  && !submittingTable.value
))
const tableReviewStateText = computed(() => {
  if (tableSubmitted.value) return '本桌结果已提交'
  if (board.value?.roundTable?.status === 'LOCKED') return '本桌结果已锁定'
  if (confirmationReady.value) return '确认已齐'
  return '等待同桌确认'
})
const currentSubmittedCount = computed(() => Number(currentBoardEntry.value?.submittedCount || peerScores.value.length || 0))
const currentExpectedCount = computed(() => Number(currentBoardEntry.value?.expectedCount || 0))
const tableScoresReady = computed(() => (
  currentSubmittedCount.value >= currentExpectedCount.value
))
const scoreStats = computed(() => {
  if (!normalScores.value.length) return null
  const totals = normalScores.value.map((score) => Number(score.totalScore || 0))
  const average = totals.reduce((sum, value) => sum + value, 0) / totals.length
  return {
    average: Math.round(average),
    highest: Math.max(...totals),
    lowest: Math.min(...totals),
  }
})
const scoreReference = computed(() => {
  if (!scoreStats.value) return ''
  return `平均 ${scoreStats.value.average} 分，最高 ${scoreStats.value.highest} 分，最低 ${scoreStats.value.lowest} 分`
})
const minFinalCommentLength = computed(() => Number(captainConfig.value?.commentMinLength ?? captainConfig.value?.minCommentLength ?? 0))
const captainScoreMax = computed(() => Number(captainConfig.value?.dimensions?.[0]?.maxScore || 50))
const finalCommentLength = computed(() => countEffectiveChars(form.comments))
const finalCountText = computed(() => (
  isFeedbackOnlyCompetition.value
    ? '诊断意见'
    : `晋级 ${advancedUuids.value.length} / ${advanceTargetCount.value}`
))
const finalCommentPlaceholder = computed(() => (
  isFeedbackOnlyCompetition.value
    ? '请填写是否适合原投报组别、主要风格偏差、建议投报组别、报名信息补充建议和产品改进建议。'
    : '请写下本桌讨论后的综合意见，作为参赛方最终可见反馈。'
))
const consensusScoreValid = computed(() => (
  Number.isInteger(Number(form.consensusScore))
  && Number(form.consensusScore) > 0
  && Number(form.consensusScore) <= captainScoreMax.value
))
const canFinalize = computed(() => (
  !tableLocked.value
  && tableScoresReady.value
  && consensusScoreValid.value
  && finalCommentLength.value >= minFinalCommentLength.value
))
const finalizeHint = computed(() => {
  if (tableLocked.value) return tableSubmitted.value ? '本桌结果已提交，暂不可修改。' : '本桌结果已锁定，暂不可修改。'
  if (!tableScoresReady.value) {
    const expectedText = currentExpectedCount.value > 0 ? currentExpectedCount.value : '-'
    return `同桌评分未完成（${currentSubmittedCount.value}/${expectedText}），齐全后再填写桌长意见。`
  }
  if (!consensusScoreValid.value) return `请填写 1-${captainScoreMax.value} 的共识分。`
  if (finalCommentLength.value < minFinalCommentLength.value) return `综合评语还差 ${minFinalCommentLength.value - finalCommentLength.value} 字。`
  return ''
})
const finalButtonText = computed(() => {
  if (!tableLocked.value) return '保存这款酒的桌长意见'
  return tableSubmitted.value ? '本桌结果已提交' : '本桌结果已锁定'
})

function collectCaptainDraft() {
  return {
    consensusScore: form.consensusScore,
    comments: form.comments,
    advanced: form.advanced,
  }
}

function hasCaptainDraftContent() {
  return String(form.consensusScore ?? '').trim() !== ''
    || String(form.comments || '').trim() !== ''
    || Boolean(form.advanced)
}

function persistCaptainDraft() {
  if (!draftReady || !captainDraftKey || tableLocked.value) return
  if (!hasCaptainDraftContent()) {
    clearDraft(captainDraftKey)
    return
  }
  writeDraft(captainDraftKey, collectCaptainDraft())
}

function scheduleCaptainDraftSave() {
  if (!draftReady) return
  window.clearTimeout(draftTimer)
  draftTimer = window.setTimeout(persistCaptainDraft, 700)
}

function flushCaptainDraft() {
  if (!draftReady) return
  window.clearTimeout(draftTimer)
  persistCaptainDraft()
}

function handleCaptainDraftVisibility() {
  if (document.visibilityState === 'hidden') flushCaptainDraft()
}

async function loadBoard() {
  loadingBoard.value = true
  try {
    board.value = await fetchCaptainBoard()
    advancedUuids.value = board.value.entries.filter((item) => item.advanced).map((item) => item.uuid)
  } finally {
    loadingBoard.value = false
  }
}

async function loadDetail() {
  if (!uuid.value) return
  draftReady = false
  window.clearTimeout(draftTimer)
  entry.value = await fetchEntry(uuid.value)
  const competitionId = entry.value?.competitionId || me.value?.competitionId
  captainConfig.value = competitionId
    ? await fetchScoreConfig('CAPTAIN', competitionId, uuid.value)
    : null
  tableScores.value = await fetchTableScores(uuid.value)
  expandedCommentIds.value = new Set()
  captainDraftKey = draftKey(me.value?.id, uuid.value)
  if (finalScore.value) {
    form.consensusScore = finalScore.value?.consensusScore || finalScore.value?.totalScore || ''
    form.comments = finalScore.value?.comments || ''
    form.advanced = Boolean(finalScore.value?.advanced || entry.value.advanced)
    clearDraft(captainDraftKey)
  } else {
    const draft = readDraft(captainDraftKey)
    form.consensusScore = draft?.consensusScore ?? ''
    form.comments = draft?.comments ?? ''
    form.advanced = Boolean(draft?.advanced ?? entry.value?.advanced)
  }
  await nextTick()
  draftReady = true
}

async function redirectRankingTaskIfNeeded() {
  try {
    const currentTask = selectCurrentTask(await fetchCompetitions())
    if (!isRankingTaskType(currentTask?.taskType)) return false
    router.replace(currentTask.roundTableId ? `/ranking/${currentTask.roundTableId}` : '/competitions')
    return true
  } catch {
    return false
  }
}

async function submitFinal() {
  if (!canFinalize.value) return
  const captainDimension = captainConfig.value?.dimensions?.[0] || { key: 'consensus', label: '共识分', maxScore: captainScoreMax.value }
  const payload = {
    dimensions: [{
      key: captainDimension.key,
      label: captainDimension.label,
      score: Math.round(Number(form.consensusScore)),
      maxScore: captainDimension.maxScore || captainScoreMax.value,
      notePrompt: captainDimension.notePrompt,
      note: form.comments.trim(),
    }],
    consensusScore: Math.round(Number(form.consensusScore)),
    comments: form.comments,
  }
  if (!isFeedbackOnlyCompetition.value) {
    payload.advanced = form.advanced
  }
  await finalizeTableScore(uuid.value, payload)
  draftReady = false
  window.clearTimeout(draftTimer)
  clearDraft(captainDraftKey)
  message.value = '桌长意见已保存'
  window.setTimeout(() => router.push('/captain'), 420)
}

function peerDimensionText(dimension) {
  if (!dimension.scored) return '输入项'
  return `${dimension.score}/${dimension.maxScore}`
}

function countEffectiveChars(text) {
  return String(text || '').replace(/\s+/g, '').length
}

function openNextAction() {
  if (captainSummaryState.value === 'need-score' || captainSummaryState.value === 'empty') {
    router.push('/competitions')
    return
  }
  if (!nextActionEntry.value?.uuid) return
  router.push(`/captain/${nextActionEntry.value.uuid}`)
}

function readyForFinalize(item) {
  const expected = Number(item.expectedCount || 0)
  const submitted = Number(item.submittedCount || 0)
  return Boolean(item.scored && !item.finalized && submitted >= expected)
}

function canModifyFinalOpinion(item) {
  return Boolean(item.finalized && !tableLocked.value)
}

function entryMissingScoreCount(item) {
  const expected = Number(item?.expectedCount || 0)
  const submitted = Number(item?.submittedCount || 0)
  return expected > 0 ? Math.max(0, expected - submitted) : 0
}

function boardEntryStatusText(item) {
  if (item.finalized) return `${item.finalScore} 分`
  if (readyForFinalize(item)) return '可汇总'
  if (!item.scored) return '待本人评分'
  const missing = entryMissingScoreCount(item)
  return missing > 0 ? '待同桌评分' : '待汇总'
}

function boardEntryStatusClass(item) {
  if (item.finalized) return 'status-lock'
  if (readyForFinalize(item)) return 'status-ok'
  return 'status-warn'
}

function fillConsensusScore(value) {
  form.consensusScore = Math.round(Number(value || 0))
}

function handleAdvanceToggle(event) {
  const checked = Boolean(event.target.checked)
  if (checked && advanceLimitReached.value) {
    event.target.checked = false
    advanceLimitDialogOpen.value = true
    return
  }
  form.advanced = checked
}

function isCommentExpanded(scoreId) {
  return expandedCommentIds.value.has(scoreId)
}

function toggleComment(scoreId) {
  const nextIds = new Set(expandedCommentIds.value)
  if (nextIds.has(scoreId)) nextIds.delete(scoreId)
  else nextIds.add(scoreId)
  expandedCommentIds.value = nextIds
}

function commentLines(comments = '') {
  return String(comments)
    .split('\n')
    .map((line) => line.trim())
    .filter(Boolean)
}

function commentSummary(comments = '') {
  const lines = commentLines(comments)
  const textLength = String(comments).replace(/\s/g, '').length
  return lines.length > 1 ? `评语 ${lines.length} 项 · ${textLength} 字` : `评语 ${textLength} 字`
}

function styleDisplayName(source) {
  return [source?.styleCode, source?.style].filter(Boolean).join(' ')
}

function styleCategoryText(source) {
  return source?.styleCategoryName || source?.categoryName || '-'
}

function visibleExtraFields(source) {
  return (source?.extraFields || []).filter((field) => String(field?.value || '').trim())
}

function setExtraValueRef(key, el) {
  if (el) extraValueRefs.set(key, el)
  else extraValueRefs.delete(key)
}

function isExtraExpanded(key) {
  return expandedExtraKeys.value.has(key)
}

function toggleExtra(key) {
  const next = new Set(expandedExtraKeys.value)
  if (next.has(key)) next.delete(key)
  else next.add(key)
  expandedExtraKeys.value = next
}

function measureExtraOverflow() {
  nextTick(() => {
    const next = new Set()
    for (const [key, el] of extraValueRefs) {
      if (!el) continue
      el.style.display = '-webkit-box'
      el.style.webkitBoxOrient = 'vertical'
      el.style.webkitLineClamp = '2'
      el.style.overflow = 'hidden'
      const clampedHeight = el.clientHeight
      el.style.display = 'block'
      el.style.webkitLineClamp = 'unset'
      el.style.overflow = 'visible'
      const fullHeight = el.clientHeight
      el.style.display = ''
      el.style.webkitBoxOrient = ''
      el.style.webkitLineClamp = ''
      el.style.overflow = ''
      if (fullHeight > clampedHeight + 1) next.add(key)
    }
    overflowExtraKeys.value = next
    const pruned = new Set([...expandedExtraKeys.value].filter((key) => next.has(key)))
    if (pruned.size !== expandedExtraKeys.value.size) expandedExtraKeys.value = pruned
  })
}

function openStyleDetail() {
  if (!entry.value) return
  styleDetailOpen.value = true
}

function closeStyleDetail() {
  styleDetailOpen.value = false
}

async function confirmReopenTable() {
  const roundTableId = board.value?.roundTable?.id || board.value?.competition?.roundTableId
  if (!roundTableId || reopening.value) return
  reopening.value = true
  try {
    await reopenScoreRoundTable(roundTableId)
    reopenDialogOpen.value = false
    await loadBoard()
  } finally {
    reopening.value = false
  }
}

async function submitTable() {
  const roundTableId = board.value?.roundTable?.id || board.value?.competition?.roundTableId
  if (!roundTableId || !canSubmitTable.value) return
  submittingTable.value = true
  message.value = ''
  try {
    await submitScoreRoundTable(roundTableId)
    message.value = '本桌结果已提交'
    await loadBoard()
  } catch (error) {
    message.value = error?.response?.data?.message || error?.message || '提交失败，请稍后再试。'
  } finally {
    submittingTable.value = false
  }
}

function displayShortCode(source) {
  return source?.shortCode ? `编号： ${source.shortCode}` : '编号'
}

watch(uuid, async () => {
  flushCaptainDraft()
  draftReady = false
  window.clearTimeout(draftTimer)
  message.value = ''
  styleDetailOpen.value = false
  if (uuid.value) await loadDetail()
  else await loadBoard()
})

watch(form, scheduleCaptainDraftSave, { deep: true })

watch(() => entry.value, measureExtraOverflow, { flush: 'post' })

onMounted(() => {
  window.addEventListener('resize', measureExtraOverflow)
  window.addEventListener('pagehide', flushCaptainDraft)
  document.addEventListener('visibilitychange', handleCaptainDraftVisibility)
})

onUnmounted(() => {
  flushCaptainDraft()
  window.removeEventListener('resize', measureExtraOverflow)
  window.removeEventListener('pagehide', flushCaptainDraft)
  document.removeEventListener('visibilitychange', handleCaptainDraftVisibility)
  window.clearTimeout(draftTimer)
})

onMounted(async () => {
  me.value = await fetchMe()
  if (await redirectRankingTaskIfNeeded()) return
  await loadBoard()
  await loadDetail()
})
</script>

<style scoped>
.back-link {
  border: 0;
  margin: 0 0 10px;
  padding: 0;
  color: rgba(255, 255, 255, 0.74);
  background: transparent;
  font-weight: 750;
}

.captain-top {
  padding: 16px 18px;
}

.captain-top.detail-top {
  padding-bottom: 16px;
}

.captain-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.captain-head-main {
  min-width: 0;
}

.captain-head .page-title {
  min-width: 0;
}

.captain-stats {
  display: grid;
  flex: 0 0 auto;
  gap: 3px;
  padding: 7px 10px;
  border: 1px solid rgba(255, 255, 255, 0.14);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.08);
  font-variant-numeric: tabular-nums;
}

.captain-stats div {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 10px;
}

.captain-stats span {
  color: rgba(248, 250, 252, 0.68);
  font-size: 11px;
}

.captain-stats strong {
  color: #fff;
  font-size: 13px;
  font-weight: 750;
}

.compact {
  margin-bottom: 0;
}

.captain-check-card {
  border-color: #fedf89;
  background: #fffaeb;
}

.captain-check-card.ready {
  border-color: #abefc6;
  background: #ecfdf3;
}

.check-blockers {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
}

.check-blockers span {
  border-radius: 999px;
  padding: 5px 9px;
  color: #92400e;
  background: #fff;
  font-size: 12px;
  font-weight: 750;
}

.check-action {
  margin-top: 16px;
}

.board-list,
.member-list {
  display: grid;
  gap: 10px;
  margin-top: 12px;
}

.board-row {
  border: 1px solid #e4e7ec;
  border-radius: 8px;
  background: #fff;
}

.board-entry-main {
  display: flex;
  gap: 10px;
  justify-content: space-between;
  align-items: center;
  width: 100%;
  border: 0;
  border-bottom: 1px solid #eaecf0;
  padding: 12px;
  color: #18222f;
  background: transparent;
  text-align: left;
}

.reopen-dialog-actions {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
  margin-top: 18px;
}

.board-row-footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  min-height: 48px;
  padding: 0 12px 0 14px;
}

.board-modify-button {
  flex: 0 0 auto;
  border: 1px solid #fedf89;
  border-radius: 999px;
  padding: 7px 14px;
  color: #a75517;
  background: #fffaeb;
  font-size: 13px;
  font-weight: 850;
  line-height: 1;
}

.board-row strong,
.board-row small {
  display: block;
}

.board-row small {
  margin-top: 5px;
  color: #667085;
}

.board-row em {
  flex: 0 0 auto;
  font-style: normal;
}

.advance-check,
.advance-line {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 0;
  padding: 12px 0;
  color: #344054;
  font-weight: 750;
}

.board-row-footer .advance-check {
  margin-right: auto;
  overflow-wrap: anywhere;
}

.advance-check.disabled {
  color: #98a2b3;
}

.entry-summary {
  display: grid;
  gap: 5px;
  min-width: 0;
  border-radius: 8px;
  padding: 12px;
  background: #f7f8f6;
}

.entry-summary span {
  color: #667085;
  font-size: 13px;
}

.entry-summary strong {
  overflow-wrap: anywhere;
}

.style-reference {
  margin-top: 10px;
  border: 1px solid #e4e7ec;
  border-radius: 8px;
  background: #fff;
  overflow: hidden;
}

.style-reference-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto auto;
  gap: 8px;
  align-items: center;
  width: 100%;
  border: 0;
  padding: 12px;
  color: inherit;
  background: transparent;
  text-align: left;
  appearance: none;
}

.style-reference-row:active {
  background: #fbfaf7;
}

.style-reference span {
  color: #667085;
  font-size: 13px;
}

.style-reference strong {
  min-width: 0;
  color: #18222f;
  font-size: 14px;
  overflow-wrap: anywhere;
  text-align: right;
}

.style-reference-row svg {
  width: 19px;
  height: 19px;
  stroke: #667085;
  stroke-width: 2.2;
  fill: none;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.entry-extra-list {
  display: grid;
  margin-top: 10px;
  border: 1px solid #e4e7ec;
  border-radius: 8px;
  padding: 0 12px;
  background: #fff;
}

.entry-extra-row {
  display: grid;
  grid-template-columns: minmax(0, 0.8fr) minmax(0, 1.2fr);
  gap: 12px;
  align-items: start;
  padding: 11px 0;
  border-bottom: 1px solid #eaecf0;
}

.entry-extra-row:last-child {
  border-bottom: 0;
}

.entry-extra-row span {
  color: #667085;
  font-size: 13px;
  line-height: 1.45;
}

.entry-extra-value {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  min-width: 0;
}

.entry-extra-row strong {
  min-width: 0;
  flex: 1 1 auto;
  color: #18222f;
  text-align: right;
  font-size: 14px;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.entry-extra-row strong.clamped {
  display: -webkit-box;
  overflow: hidden;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.entry-extra-row.expanded {
  grid-template-columns: minmax(0, 1fr);
  gap: 6px;
}

.entry-extra-row.expanded strong {
  text-align: left;
}

.entry-extra-toggle {
  display: grid;
  place-items: center;
  flex: 0 0 auto;
  border: 0;
  margin: -8px 0;
  padding: 8px 0;
  background: transparent;
  -webkit-tap-highlight-color: transparent;
}

.entry-extra-toggle svg {
  width: 19px;
  height: 19px;
  stroke: #667085;
  stroke-width: 2.2;
  fill: none;
  stroke-linecap: round;
  stroke-linejoin: round;
  transition: transform 0.18s ease;
}

.entry-extra-row.expanded .entry-extra-toggle svg {
  transform: rotate(90deg);
}

.score-title {
  margin-top: 18px;
}

.captain-alert {
  display: flex;
  gap: 10px;
  justify-content: space-between;
  align-items: center;
  margin-top: 10px;
  border: 1px solid #fedf89;
  border-radius: 8px;
  padding: 10px 12px;
  color: #92400e;
  background: #fffaeb;
  font-size: 13px;
  font-weight: 750;
}

.captain-alert button {
  flex: 0 0 auto;
  border: 0;
  border-radius: 8px;
  padding: 7px 10px;
  color: #fff;
  background: #a75517;
  font-weight: 850;
}

.member-card {
  border: 1px solid #e4e7ec;
  border-radius: 8px;
  padding: 12px;
  background: #fff;
  min-width: 0;
}

.member-card h3 {
  margin: 0;
  font-size: 16px;
  overflow-wrap: anywhere;
}

.member-card p {
  margin: 5px 0 0;
  color: #667085;
  overflow-wrap: anywhere;
}

.member-score {
  display: grid;
  justify-items: end;
  gap: 2px;
  flex: 0 0 auto;
}

.member-score strong {
  color: #a75517;
  font-size: 22px;
  line-height: 1;
  font-variant-numeric: tabular-nums;
}

.member-card .split > div {
  min-width: 0;
}

.dimension-notes {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px 10px;
  margin-top: 12px;
}

.dimension-notes > div {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  gap: 6px;
  min-width: 0;
  border-bottom: 1px solid #eef0ee;
  padding: 0 0 6px;
}

.dimension-notes > div > span {
  flex: 1 1 auto;
  min-width: 0;
  overflow: hidden;
  color: #667085;
  font-size: 12px;
  font-weight: 700;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dimension-notes > div.wide {
  display: grid;
  grid-column: 1 / -1;
  gap: 4px;
}

.dimension-notes > div.wide strong {
  text-align: left;
}

.peer-check-value {
  display: grid;
  gap: 4px;
  min-width: 0;
}

.peer-option-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.peer-option-tags span {
  padding: 2px 7px;
  border-radius: 999px;
  color: #5c4634;
  background: #f3eadf;
  font-size: 12px;
  font-weight: 800;
  line-height: 1.4;
}

.peer-option-tags span.empty {
  color: #98a2b3;
  background: #f3f4f5;
}

.dimension-notes strong {
  flex: 0 0 auto;
  color: #18222f;
  font-size: 12px;
  font-weight: 850;
  font-variant-numeric: tabular-nums;
  text-align: right;
  white-space: nowrap;
}

.member-comment-block {
  margin-top: 12px;
  border-top: 1px solid #eaecf0;
  padding-top: 10px;
}

.comment-toggle {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  width: 100%;
  border: 0;
  border-radius: 8px;
  padding: 9px 10px;
  color: #475467;
  background: #f7f8f6;
  text-align: left;
}

.comment-toggle span {
  min-width: 0;
  overflow: hidden;
  font-size: 13px;
  font-weight: 750;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.comment-toggle strong {
  flex: 0 0 auto;
  color: #a75517;
  font-size: 13px;
  font-weight: 850;
}

.member-comment-list {
  display: grid;
  gap: 8px;
  margin-top: 8px;
}

.member-comment {
  margin: 0;
  border-radius: 8px;
  padding: 9px 10px;
  color: #344054;
  background: #fbfbfa;
  font-size: 14px;
  line-height: 1.55;
  overflow-wrap: anywhere;
  word-break: break-word;
}

.final-card {
  padding-bottom: 22px;
}

.final-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
}

.final-count {
  flex: 0 0 auto;
  border-radius: 999px;
  padding: 5px 9px;
  color: #92400e;
  background: #fffaeb;
  font-size: 12px;
  font-weight: 800;
  font-variant-numeric: tabular-nums;
}

.score-reference-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin-top: 14px;
}

.score-reference-grid button {
  display: grid;
  gap: 4px;
  border: 1px solid #e4e7ec;
  border-radius: 8px;
  padding: 9px 10px;
  color: #344054;
  background: #f7f8f6;
  text-align: left;
}

.score-reference-grid span {
  color: #667085;
  font-size: 12px;
  font-weight: 750;
}

.score-reference-grid strong {
  color: #18222f;
  font-size: 19px;
  font-weight: 850;
  font-variant-numeric: tabular-nums;
}

.score-field {
  margin-top: 12px;
}

.field-count {
  float: right;
  color: #667085;
  font-size: 12px;
  font-weight: 750;
}

.final-advance {
  margin-top: 12px;
  border: 1px solid #d0d5dd;
  border-radius: 8px;
  padding: 11px 12px;
  background: #fff;
}

.final-advance.active {
  border-color: #fedf89;
  color: #92400e;
  background: #fffaeb;
}

.final-advance input {
  width: 18px;
  height: 18px;
  accent-color: #a75517;
}

.advance-limit-overlay {
  position: fixed;
  inset: 0;
  z-index: 60;
  display: grid;
  place-items: center;
  padding: 24px;
  background: rgba(15, 23, 42, 0.42);
}

.advance-limit-dialog {
  width: min(320px, 100%);
  border-radius: 14px;
  padding: 18px;
  background: #fff;
  box-shadow: 0 20px 50px rgba(15, 23, 42, 0.25);
}

.advance-limit-dialog h2 {
  margin: 0 0 8px;
  color: #101828;
  font-size: 18px;
}

.advance-limit-dialog p {
  margin: 0 0 16px;
  color: #475467;
  font-size: 14px;
  line-height: 1.6;
}

.submit-hint {
  margin: 8px 0 0;
  color: #b54708;
  text-align: center;
  font-size: 13px;
  font-weight: 750;
}

@media (max-width: 380px) {
  .dimension-notes {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

.ok-text {
  color: #067647;
}

.warn-text {
  color: #b54708;
}

.message {
  margin: 12px 0 0;
  color: #067647;
  text-align: center;
  font-size: 14px;
  font-weight: 750;
}
</style>
