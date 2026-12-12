<template>
  <div class="results-page">
    <section class="result-hero">
      <div>
        <h1>我的结果</h1>
        <p>{{ resultHeroText }}</p>
      </div>
      <div class="result-stats">
        <span><small>参赛酒款</small><b>{{ results.length }}</b></span>
        <span><small>已发布</small><b>{{ publishedEntries.length }}</b></span>
        <span><small>{{ resultStatsThirdLabel }}</small><b>{{ resultStatsThirdValue }}</b></span>
      </div>
    </section>

    <section v-if="results.length" class="result-workbench">
      <aside class="result-sidebar brewer-card">
        <div class="filter-panel">
          <el-input v-model="keyword" placeholder="搜索酒名 / 编号 / 赛事" clearable />
          <div class="filter-tabs" aria-label="结果筛选">
            <button
              v-for="item in filterOptions"
              :key="item.value"
              :class="{ active: statusFilter === item.value }"
              type="button"
              @click="statusFilter = item.value"
            >
              {{ item.label }}
            </button>
          </div>
        </div>

        <div v-if="groupedResults.length" class="competition-groups">
          <section v-for="group in groupedResults" :key="group.competitionId || group.competitionName" class="competition-group">
            <div class="group-title">
              <strong>{{ group.competitionName }}</strong>
              <small>{{ group.entries.length }} 款</small>
            </div>
            <button
              v-for="entry in group.entries"
              :key="entry.entryId"
              :class="['result-entry', { active: entry.entryId === selectedId }]"
              type="button"
              @click="selectEntry(entry.entryId)"
            >
              <span class="result-entry-head">
                <strong :title="entry.entryName">{{ entry.entryName }}</strong>
                <span :class="['label-chip', `tone-${resultTone(entry)}`]" :title="resultEntryBadge(entry)">
                  {{ resultEntryBadge(entry) }}
                </span>
              </span>
              <small :title="entry.categoryName || '组别待确认'">{{ entry.categoryName || '组别待确认' }}</small>
            </button>
          </section>
        </div>

        <div v-else class="side-empty">
          <strong>没有匹配的酒款</strong>
          <p>换一个关键词或筛选条件</p>
        </div>
      </aside>

      <main class="result-detail">
        <template v-if="selectedEntry?.published">
          <section class="result-summary-card brewer-card">
            <div class="result-overview-head">
              <div class="summary-title">
                <h2>{{ selectedEntry.entryName }}</h2>
                <p>{{ selectedEntry.competitionName || '赛事信息待确认' }}</p>
              </div>

              <div class="result-actions">
                <button
                  v-if="!isFeedbackOnlySelectedEntry"
                  class="primary-action"
                  type="button"
                  :disabled="!selectedEntry.certificateAvailable"
                  @click="downloadCertificate"
                >
                  下载证书
                </button>
                <RouterLink class="secondary-action" to="/portal/my">查看参赛进度</RouterLink>
              </div>
            </div>

            <div :class="['result-outcome-grid', { 'feedback-only': isFeedbackOnlySelectedEntry }]">
              <section class="outcome-card">
                <small>{{ isFeedbackOnlySelectedEntry ? '诊断结果' : '最终结果' }}</small>
                <strong>{{ resultOutcome }}</strong>
              </section>
              <section>
                <small>综合得分</small>
                <strong>{{ finalScoreText }}</strong>
              </section>
              <section v-if="!isFeedbackOnlySelectedEntry">
                <small>证书状态</small>
                <strong>{{ certificateStatusText }}</strong>
              </section>
            </div>

            <dl class="entry-meta">
              <div>
                <dt>参赛组别</dt>
                <dd>{{ selectedEntry.categoryName || '组别待确认' }}</dd>
              </div>
              <div>
                <dt>基础风格</dt>
                <dd>{{ selectedEntry.style || '风格待确认' }}</dd>
              </div>
              <div>
                <dt>{{ isFeedbackOnlySelectedEntry ? '诊断状态' : '组内规模' }}</dt>
                <dd>{{ isFeedbackOnlySelectedEntry ? diagnosisStatusText : categoryEntryCountText }}</dd>
              </div>
            </dl>
          </section>

          <section v-if="captainScore" class="captain-card brewer-card">
            <div class="section-heading">
              <h2 class="portal-section-title">综合评语</h2>
              <span>{{ scoreWithMax(captainScore, true) }}</span>
            </div>
            <p>{{ readableComment(captainScore.comments, '暂无综合文字反馈') }}</p>
          </section>

          <section class="feedback-card brewer-card">
            <div class="section-heading">
              <h2 class="portal-section-title">评审反馈</h2>
              <span>{{ judgeScores.length }} 条</span>
            </div>
            <div v-if="judgeScores.length" class="feedback-list">
              <article v-for="score in judgeScores" :key="score.judgeLabel" class="feedback-row">
                <header class="feedback-head">
                  <div>
                    <strong>{{ judgeDisplayName(score) }}</strong>
                    <small v-if="judgeDisplayName(score) !== scoreRoleLabel(score.judgeRoleType)">{{ scoreRoleLabel(score.judgeRoleType) }}</small>
                  </div>
                  <span>{{ scoreWithMax(score) }}</span>
                </header>

                <div v-if="score.dimensions?.length" class="dimension-table">
                  <div
                    v-for="dimension in score.dimensions"
                    :key="dimension.key || dimension.label"
                    :class="['dimension-row', { 'dimension-row-wide': isDimensionCheckbox(dimension) }]"
                  >
                    <span :title="dimension.label || dimension.key">{{ dimension.label || dimension.key }}</span>
                    <template v-if="isDimensionCheckbox(dimension)">
                      <strong v-if="isDimensionScored(dimension)">{{ formatScore(dimension.score) }} / {{ formatScore(dimension.maxScore) }}</strong>
                      <div class="dimension-option-tags">
                        <span v-for="option in dimension.selectedOptions || []" :key="option">{{ option }}</span>
                        <span v-if="!(dimension.selectedOptions || []).length" class="empty">未选择</span>
                      </div>
                    </template>
                    <strong v-else>{{ dimensionScoreText(dimension) }}</strong>
                    <em v-if="isDimensionScored(dimension) || isDimensionCheckbox(dimension)">{{ readableComment(dimension.note, '') }}</em>
                  </div>
                </div>
              </article>
            </div>
            <p v-else class="empty-feedback">组委会暂未发布评审反馈</p>
          </section>

          <section v-if="resultDetail.roundResults.length" class="round-result-card brewer-card">
            <div class="section-heading">
              <h2 class="portal-section-title">{{ isFeedbackOnlySelectedEntry ? '诊断记录' : '晋级与奖项记录' }}</h2>
              <span>{{ resultDetail.roundResults.length }} 条</span>
            </div>
            <div class="round-result-list">
              <span v-for="(roundResult, index) in resultDetail.roundResults" :key="`${roundResult.resultType}-${roundResult.rankNo}-${index}`">
                <small>{{ resultTypeLabel(roundResult.resultType || roundResult.awardType) }}</small>
                <strong>{{ roundResult.awardName || roundResult.slotLabel || resultTypeLabel(roundResult.resultType) }}</strong>
                <em v-if="roundResult.rankNo">第 {{ roundResult.rankNo }} 名</em>
              </span>
            </div>
          </section>
        </template>

        <section v-else-if="selectedEntry" class="locked-card brewer-card">
          <span :class="['label-chip', `tone-${resultTone(selectedEntry)}`]">{{ resultStatusLabel(selectedEntry) }}</span>
          <h2>{{ selectedEntry.entryName }}</h2>
          <p>{{ selectedEntry.lockReason || lockedResultHint }}</p>
          <dl class="entry-meta locked-meta">
            <div>
              <dt>赛事</dt>
              <dd>{{ selectedEntry.competitionName || '赛事信息待确认' }}</dd>
            </div>
            <div>
              <dt>参赛组别</dt>
              <dd>{{ selectedEntry.categoryName || '组别待确认' }}</dd>
            </div>
            <div>
              <dt>基础风格</dt>
              <dd>{{ selectedEntry.style || '风格待确认' }}</dd>
            </div>
          </dl>
          <div class="locked-timeline">
            <h3>参赛进度</h3>
            <ol class="timeline-list">
              <li
                v-for="step in lockedSteps"
                :key="step.label"
                :class="['timeline-step', step.state]"
              >
                <span class="step-mark" aria-hidden="true" />
                <div class="step-body">
                  <strong>{{ step.label }}</strong>
                  <small>{{ step.hint }}</small>
                </div>
              </li>
            </ol>
          </div>
          <div class="empty-actions">
            <RouterLink to="/portal/my">返回我的参赛</RouterLink>
            <RouterLink to="/portal/entries">查看酒款资料</RouterLink>
          </div>
        </section>

        <section v-else class="locked-card brewer-card">
          <h2>当前暂无已发布结果</h2>
          <p>选择左侧酒款，查看结果状态和发布后的反馈</p>
          <div class="empty-actions">
            <RouterLink to="/portal/my">查看我的参赛</RouterLink>
            <RouterLink to="/portal/events">浏览开放赛事</RouterLink>
          </div>
        </section>
      </main>
    </section>

    <section v-else class="locked-card brewer-card">
      <h2>还没有参赛酒款</h2>
      <p>提交报名后，比赛结果会在发布后显示</p>
      <div class="empty-actions">
        <RouterLink to="/portal/my">查看我的参赛</RouterLink>
        <RouterLink to="/portal/events">浏览开放赛事</RouterLink>
      </div>
    </section>
  </div>
</template>

<script setup>
import { computed, onMounted, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { downloadPortalResultCertificate, fetchPortalResultCertificateTicket, fetchPortalResultDetail, fetchPortalResults } from '@/api/portal'
import { entryStatusMeta, isEntryAwarded, isEntryResultPublished, isEntryStored } from './portalViewModels'

const route = useRoute()
const router = useRouter()
const results = ref([])
const selectedId = ref(null)
const keyword = ref('')
const statusFilter = ref('all')
const resultDetail = ref({ summary: null, scores: [], roundResults: [] })

const selectedEntry = computed(() => resultDetail.value.summary || results.value.find((entry) => entry.entryId === selectedId.value))
const hasOnlyFeedbackResults = computed(() => results.value.length > 0 && results.value.every((entry) => isFeedbackOnlyEntry(entry)))
const filterOptions = computed(() => {
  const options = [
    { label: '全部', value: 'all' },
    { label: '已发布', value: 'published' },
    { label: '待发布', value: 'locked' },
  ]
  if (!hasOnlyFeedbackResults.value) options.push({ label: '已获奖', value: 'awarded' })
  return options
})
const publishedEntries = computed(() => results.value.filter((entry) => isEntryResultPublished(entry)))
const awardedEntries = computed(() => results.value.filter((entry) => isEntryAwarded(entry)))
const isFeedbackOnlySelectedEntry = computed(() => isFeedbackOnlyEntry(selectedEntry.value))
const captainScore = computed(() => resultDetail.value.scores.find((score) => score.finalScore) || null)
const judgeScores = computed(() => resultDetail.value.scores.filter((score) => !score.finalScore))
const finalScore = computed(() => captainScore.value?.consensusScore || captainScore.value?.totalScore || null)
const finalScoreMax = computed(() => scoreMax(captainScore.value) || 50)
const awardTitle = computed(() => selectedEntry.value?.awardName || selectedEntry.value?.roundResult?.awardName || selectedEntry.value?.roundResult?.slotLabel || '')
const resultOutcome = computed(() => {
  if (isFeedbackOnlySelectedEntry.value) return '风格诊断'
  return awardTitle.value || '未获奖'
})
const resultStatsThirdLabel = computed(() => (hasOnlyFeedbackResults.value ? '诊断发布' : '已获奖'))
const resultStatsThirdValue = computed(() => (hasOnlyFeedbackResults.value ? publishedEntries.value.length : awardedEntries.value.length))
const resultHeroText = computed(() => {
  if (!results.value.length) return '提交报名后，比赛结果会在发布后显示'
  if (hasOnlyFeedbackResults.value) return `已发布 ${publishedEntries.value.length} 款，待发布 ${results.value.length - publishedEntries.value.length} 款`
  return `已发布 ${publishedEntries.value.length} 款，已获奖 ${awardedEntries.value.length} 款，待发布 ${results.value.length - publishedEntries.value.length} 款`
})
const lockedResultHint = computed(() => (
  isFeedbackOnlySelectedEntry.value
    ? '组委会发布诊断结果后，这里会显示评分、评语和桌长综合意见'
    : '组委会确认并发布结果后，这里会显示评分、评语和奖项信息'
))
const lockedSteps = computed(() => {
  const entry = selectedEntry.value
  const paid = Boolean(entry) && entry.status !== 'PENDING_PAYMENT'
  const stored = isEntryStored(entry)
  const resultPublished = isEntryResultPublished(entry)
  const steps = [
    { label: '提交资料', done: true, hint: '酒款资料已提交' },
    { label: '支付报名费', done: paid, hint: paid ? '报名费已支付' : '等待支付报名费' },
    { label: '样品入库', done: stored, hint: stored ? '样品已完成入库' : '等待组委会确认入库' },
    { label: '结果发布', done: resultPublished, hint: resultPublished ? '结果已发布' : '等待组委会发布结果' },
  ]
  const canceled = entry?.status === 'CANCELED'
  const currentIndex = canceled ? -1 : steps.findIndex((step) => !step.done)
  return steps.map((step, index) => ({
    ...step,
    state: step.done ? 'done' : index === currentIndex ? 'current' : 'pending',
  }))
})
const categoryEntryCountText = computed(() => {
  const count = Number(selectedEntry.value?.categoryEntryCount || 0)
  return count ? `${count} 款参赛酒` : '待确认'
})
const diagnosisStatusText = computed(() => (selectedEntry.value?.published ? '已发布' : '待发布'))
const finalScoreText = computed(() => {
  if (finalScore.value === null || finalScore.value === undefined || finalScore.value === '') return '待确认'
  return `${formatScore(finalScore.value)} / ${formatScore(finalScoreMax.value)}`
})
const certificateStatusText = computed(() => {
  if (!isEntryAwarded(selectedEntry.value)) return '无获奖证书'
  return selectedEntry.value?.certificateAvailable ? '下载开放' : '暂未开放'
})
const filteredResults = computed(() => {
  const word = keyword.value.trim().toLowerCase()
  return results.value.filter((entry) => {
    const text = `${entry.entryName || ''} ${entry.competitionName || ''} ${entry.categoryName || ''} ${entry.style || ''} ${entry.entryId || ''}`.toLowerCase()
    const hitWord = !word || text.includes(word)
    const published = isEntryResultPublished(entry)
    const awarded = isEntryAwarded(entry)
    const hitStatus = statusFilter.value === 'all'
      || (statusFilter.value === 'published' && published)
      || (statusFilter.value === 'locked' && !published)
      || (statusFilter.value === 'awarded' && awarded)
    return hitWord && hitStatus
  })
})
const groupedResults = computed(() => {
  const groups = new Map()
  filteredResults.value.forEach((entry) => {
    const key = entry.competitionId || entry.competitionName || 'unknown'
    if (!groups.has(key)) {
      groups.set(key, {
        competitionId: entry.competitionId,
        competitionName: entry.competitionName || '赛事信息待确认',
        entries: [],
      })
    }
    groups.get(key).entries.push(entry)
  })
  return Array.from(groups.values())
})

onMounted(async () => {
  results.value = await fetchPortalResults()
  selectedId.value = resolveInitialEntryId()
})

watch(selectedId, async (id) => {
  if (!id) {
    resultDetail.value = { summary: null, scores: [], roundResults: [] }
    return
  }
  resultDetail.value = await fetchPortalResultDetail(id)
  router.replace({ path: '/portal/results', query: { entryId: id } })
})

watch(() => route.query, () => {
  const nextId = resolveInitialEntryId()
  if (nextId && nextId !== selectedId.value) {
    selectedId.value = nextId
  }
})

watch(hasOnlyFeedbackResults, (onlyFeedback) => {
  if (onlyFeedback && statusFilter.value === 'awarded') {
    statusFilter.value = 'all'
  }
})

function resolveInitialEntryId() {
  const queryEntryId = Number(route.query.entryId || 0)
  if (queryEntryId && results.value.some((entry) => entry.entryId === queryEntryId)) {
    return queryEntryId
  }
  const queryCompetitionId = Number(route.query.competitionId || 0)
  if (queryCompetitionId) {
    const competitionEntry = results.value.find((entry) => entry.competitionId === queryCompetitionId && isEntryResultPublished(entry))
      || results.value.find((entry) => entry.competitionId === queryCompetitionId)
    if (competitionEntry) {
      return competitionEntry.entryId
    }
  }
  return publishedEntries.value[0]?.entryId || results.value[0]?.entryId || null
}

function selectEntry(entryId) {
  selectedId.value = entryId
}

function resultStatusLabel(entry) {
  if (isFeedbackOnlyEntry(entry)) {
    if (isEntryResultPublished(entry)) return '诊断已发布'
    if (entry.status === 'STORED') return '待发布'
    return entryStatusMeta[entry.status]?.label || '待发布'
  }
  if (isEntryAwarded(entry)) return '已获奖'
  if (isEntryResultPublished(entry)) return '未获奖'
  if (entry.status === 'STORED') return '待发布'
  return entryStatusMeta[entry.status]?.label || '待发布'
}

function resultTone(entry) {
  if (isFeedbackOnlyEntry(entry)) {
    if (isEntryResultPublished(entry)) return 'green'
    if (entry.status === 'STORED') return 'blue'
    return entryStatusMeta[entry.status]?.tone || 'muted'
  }
  if (isEntryAwarded(entry)) return 'gold'
  if (isEntryResultPublished(entry)) return 'green'
  if (entry.status === 'STORED') return 'blue'
  return entryStatusMeta[entry.status]?.tone || 'muted'
}

function resultEntryBadge(entry) {
  if (!isFeedbackOnlyEntry(entry) && isEntryAwarded(entry)) {
    return entry.awardName || entry.roundResult?.awardName || '已获奖'
  }
  return resultStatusLabel(entry)
}

function resultTypeLabel(type) {
  const labels = {
    EVALUATED: '风格诊断',
    ADVANCE: '晋级',
    RANK: '排序',
    MEDAL: '组别奖项',
    CHAMPION: '总冠军',
  }
  return labels[type] || '晋级与奖项'
}

function isFeedbackOnlyEntry(entry) {
  return entry?.competitionType === 'FEEDBACK_ONLY'
}

function scoreRoleLabel(role) {
  const labels = {
    CROSS: '跨界评审',
    PROFESSIONAL: '专业评审',
    CAPTAIN: '桌长',
  }
  return labels[role] || '评审'
}

function judgeDisplayName(score) {
  const roleLabel = scoreRoleLabel(score.judgeRoleType)
  if (!score.judgeLabel || /#\s*\d+/.test(score.judgeLabel) || /^评审\s*\d+$/i.test(score.judgeLabel)) return roleLabel
  return score.judgeLabel
}

function isDimensionScored(dimension) {
  if (dimension?.scored !== undefined && dimension?.scored !== null) return Boolean(dimension.scored)
  return !dimension?.kind || dimension.kind === 'SCORE'
}

function isDimensionCheckbox(dimension) {
  if (dimension?.checkbox !== undefined && dimension?.checkbox !== null) return Boolean(dimension.checkbox)
  return dimension?.kind === 'CHECK'
}

function scoreMax(score) {
  if (!score?.dimensions?.length) return null
  return score.dimensions
    .filter(isDimensionScored)
    .reduce((sum, dimension) => sum + Number(dimension.maxScore || 0), 0) || null
}

function scoreWithMax(score, consensus = false) {
  const value = consensus ? (score?.consensusScore || score?.totalScore) : score?.totalScore
  if (value === null || value === undefined || value === '') return '待确认'
  const max = scoreMax(score)
  return max ? `${formatScore(value)} / ${formatScore(max)}` : formatScore(value)
}

function dimensionScoreText(dimension) {
  if (!isDimensionScored(dimension)) return String(dimension?.note || '').trim() || '-'
  if (dimension?.score === null || dimension?.score === undefined || dimension?.score === '') return '-'
  if (dimension.maxScore !== null && dimension.maxScore !== undefined && dimension.maxScore !== '') {
    return `${formatScore(dimension.score)} / ${formatScore(dimension.maxScore)}`
  }
  return formatScore(dimension.score)
}

function formatScore(value) {
  const number = Number(value)
  if (!Number.isFinite(number)) return value
  return Number.isInteger(number) ? String(number) : number.toFixed(1)
}

function readableComment(value, fallback) {
  const normalized = String(value || '').trim()
  if (!normalized) return fallback
  return normalized
}

function saveCertificateBlob(blob, filename) {
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = filename || buildCertificateFilename(blob)
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.setTimeout(() => window.URL.revokeObjectURL(url), 120000)
}

async function downloadCertificate() {
  if (!selectedEntry.value?.entryId || !selectedEntry.value?.certificateAvailable) return
  try {
    const ticket = await fetchPortalResultCertificateTicket(selectedEntry.value.entryId).catch(() => null)
    if (ticket?.direct && ticket.url) {
      try {
        // OSS 默认域名会给 PDF 加 attachment，先取回字节再按原文件名保存
        const response = await fetch(ticket.url, { mode: 'cors', credentials: 'omit' })
        if (!response.ok) {
          throw new Error(`OSS ${response.status}`)
        }
        saveCertificateBlob(await response.blob(),
          ticket.fileName || selectedEntry.value.certificateFilename)
        return
      } catch {
        // 直连失败时回退到应用内下载
      }
    }

    // 本地存储、签名失败或直连失败时继续走原下载接口
    const blob = await downloadPortalResultCertificate(selectedEntry.value.entryId)
    saveCertificateBlob(blob, selectedEntry.value.certificateFilename)
  } catch {
    ElMessage.error('证书暂未开放下载')
  }
}

function buildCertificateFilename(blob) {
  const extensionByType = {
    'application/pdf': 'pdf',
    'image/png': 'png',
    'image/jpeg': 'jpg',
  }
  const extension = extensionByType[blob.type] || 'bin'
  return `${selectedEntry.value?.entryName || '证书'}.${extension}`
}
</script>

<style scoped>
.results-page {
  display: grid;
  gap: 18px;
}

.result-hero {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 24px;
  align-items: end;
  padding: 22px 24px;
  color: #fff6df;
  background:
    linear-gradient(135deg, rgba(34, 25, 17, 0.96), rgba(92, 55, 18, 0.9)),
    repeating-linear-gradient(90deg, rgba(255, 250, 240, 0.06) 0 1px, transparent 1px 16px);
  border-radius: 8px;
}

.result-hero h1 {
  margin: 0 0 6px;
  font-size: 34px;
  line-height: 1.1;
}

.result-hero p {
  margin: 0;
  color: #ead9b7;
}

.result-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(82px, 1fr));
  gap: 10px;
}

.result-stats span {
  min-height: 70px;
  padding: 12px;
  background: rgba(255, 250, 240, 0.12);
  border: 1px solid rgba(255, 250, 240, 0.18);
  border-radius: 8px;
}

.result-stats small,
.result-stats b {
  display: block;
}

.result-stats small {
  color: #ead9b7;
}

.result-stats b {
  margin-top: 5px;
  font-size: 27px;
}

.result-workbench {
  display: grid;
  grid-template-columns: 360px minmax(0, 1fr);
  gap: 18px;
  align-items: start;
}

.result-sidebar,
.result-summary-card,
.captain-card,
.feedback-card,
.round-result-card,
.locked-card {
  padding: 22px;
}

.result-sidebar {
  position: sticky;
  top: 92px;
  max-height: calc(100vh - 116px);
  overflow: auto;
  scrollbar-color: rgba(87, 58, 26, 0.24) rgba(255, 250, 240, 0.5);
  scrollbar-width: thin;
}

.result-sidebar::-webkit-scrollbar {
  width: 6px;
}

.result-sidebar::-webkit-scrollbar-track {
  background: rgba(255, 250, 240, 0.5);
  border-radius: 999px;
}

.result-sidebar::-webkit-scrollbar-thumb {
  background: rgba(87, 58, 26, 0.24);
  border-radius: 999px;
}

.result-sidebar::-webkit-scrollbar-thumb:hover {
  background: rgba(87, 58, 26, 0.34);
}

.filter-panel {
  display: grid;
  gap: 12px;
}

.filter-tabs {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}

.filter-tabs button {
  min-height: 34px;
  padding: 0 8px;
  color: #6b4710;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.12);
  border-radius: 8px;
  font-weight: 800;
}

.filter-tabs button.active {
  color: #fff6df;
  background: #2b1d10;
  border-color: #2b1d10;
}

.competition-groups {
  display: grid;
  gap: 16px;
  margin-top: 18px;
}

.competition-group {
  display: grid;
  gap: 8px;
}

.group-title {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  color: #6b4710;
}

.group-title strong {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.group-title small {
  color: #746a5f;
  white-space: nowrap;
}

.result-entry {
  display: grid;
  gap: 4px;
  width: 100%;
  padding: 10px 12px;
  text-align: left;
  color: #2b1d10;
  background: #fff8ec;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
}

.result-entry.active {
  background: #fffdf7;
  border-color: rgba(184, 117, 23, 0.38);
  box-shadow: inset 3px 0 0 #3d7d50;
}

.result-entry-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-width: 0;
}

.result-entry-head strong {
  min-width: 0;
  overflow: hidden;
  font-size: 15px;
  line-height: 1.35;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.result-entry-head .label-chip {
  flex: 0 0 auto;
  max-width: 55%;
  min-height: 22px;
  padding: 0 8px;
  overflow: hidden;
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.result-entry small {
  overflow: hidden;
  color: #746a5f;
  font-size: 12px;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.side-empty p,
.locked-card p,
.captain-card p,
.judge-comment,
.dimension-row em {
  color: #746a5f;
  line-height: 1.65;
}

.result-detail {
  display: grid;
  gap: 18px;
  min-width: 0;
}

.result-summary-card {
  display: grid;
  gap: 18px;
}

.summary-title {
  display: grid;
  justify-items: start;
  gap: 8px;
}

.summary-title h2 {
  margin: 0;
  overflow-wrap: anywhere;
  font-size: 34px;
  line-height: 1.18;
}

.summary-title p {
  margin: 0;
  color: #746a5f;
}

.result-overview-head {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 18px;
  align-items: start;
}

.result-outcome-grid {
  display: grid;
  grid-template-columns: minmax(220px, 1.25fr) repeat(2, minmax(170px, 0.75fr));
  gap: 12px;
}

.result-outcome-grid.feedback-only {
  grid-template-columns: minmax(220px, 1.25fr) minmax(170px, 0.75fr);
}

.result-outcome-grid section {
  min-width: 0;
  min-height: 112px;
  padding: 18px;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
}

.result-outcome-grid .outcome-card {
  background:
    linear-gradient(180deg, rgba(255, 248, 226, 0.96), rgba(246, 217, 150, 0.78));
  border-color: rgba(155, 99, 23, 0.22);
}

.result-outcome-grid small,
.result-outcome-grid strong {
  display: block;
}

.result-outcome-grid small {
  color: #746a5f;
  font-size: 13px;
  font-weight: 800;
}

.result-outcome-grid strong {
  margin-top: 10px;
  overflow-wrap: anywhere;
  color: #2b1d10;
  font-size: 30px;
  line-height: 1.18;
}

.result-outcome-grid section:not(.outcome-card) strong {
  font-size: 24px;
}

.entry-meta {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 10px;
  margin: 0;
}

.entry-meta div,
.locked-meta div {
  min-width: 0;
  padding: 12px;
  background: #fffdf7;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
}

.entry-meta dt {
  margin: 0 0 7px;
  color: #746a5f;
  font-size: 13px;
}

.entry-meta dd {
  margin: 0;
  overflow-wrap: anywhere;
  color: #2b1d10;
  font-weight: 800;
  line-height: 1.4;
}

.result-actions {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 10px;
  min-width: 270px;
}

.primary-action,
.secondary-action,
.empty-actions a {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 38px;
  padding: 0 14px;
  border-radius: 8px;
  font-weight: 800;
  text-decoration: none;
}

.primary-action {
  color: #fff6df;
  background: #2b1d10;
  border: 1px solid rgba(43, 29, 16, 0.2);
}

.primary-action:disabled {
  cursor: not-allowed;
  color: #877968;
  background: #eadbc1;
}

.secondary-action,
.empty-actions a + a {
  color: #6b4710;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.14);
}

.section-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  margin-bottom: 14px;
}

.section-heading .portal-section-title {
  margin: 0;
}

.section-heading > span {
  flex: 0 0 auto;
  color: #6b4710;
  font-weight: 800;
}

.captain-card p {
  margin: 0;
  overflow-wrap: anywhere;
  font-size: 17px;
}

.feedback-list {
  display: grid;
  gap: 14px;
}

.feedback-row {
  display: grid;
  gap: 14px;
  padding: 18px;
  background: #fff8ec;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
}

.feedback-head {
  display: flex;
  align-items: start;
  justify-content: space-between;
  gap: 16px;
}

.feedback-head div {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.feedback-head strong {
  overflow-wrap: anywhere;
  font-size: 18px;
}

.feedback-head small {
  color: #746a5f;
}

.feedback-head > span {
  flex: 0 0 auto;
  padding: 8px 12px;
  color: #2b1d10;
  background: #fffdf7;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
  font-size: 18px;
  font-weight: 900;
}

.judge-comment {
  margin: 0;
  overflow-wrap: anywhere;
}

.dimension-table {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(280px, 1fr));
  gap: 10px;
}

.dimension-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 6px 12px;
  align-items: start;
  padding: 10px 12px;
  background: #fffdf7;
  border: 1px solid rgba(87, 58, 26, 0.08);
  border-radius: 8px;
}

.dimension-row-wide {
  grid-column: 1 / -1;
}

.dimension-row > span {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  min-width: 0;
  overflow: hidden;
  overflow-wrap: anywhere;
  color: #2b1d10;
  font-weight: 800;
  line-height: 1.45;
  text-overflow: ellipsis;
}

.dimension-row > strong {
  color: #2b1d10;
  font-size: 18px;
  font-variant-numeric: tabular-nums;
  text-align: right;
  white-space: nowrap;
}

.dimension-row em {
  grid-column: 1 / -1;
  min-width: 0;
  overflow-wrap: anywhere;
  color: #746a5f;
  font-size: 13px;
  font-style: normal;
  line-height: 1.45;
}

.dimension-option-tags {
  grid-column: 1 / -1;
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.dimension-option-tags span {
  max-width: 100%;
  padding: 3px 9px;
  border: 1px solid rgba(87, 58, 26, 0.12);
  border-radius: 999px;
  color: #6b4f2a;
  background: #fbf1e2;
  font-size: 12px;
  font-weight: 800;
  line-height: 1.4;
  overflow-wrap: anywhere;
}

.dimension-option-tags span.empty {
  color: #98a2b3;
  border-color: #e4e7ec;
  background: #f3f4f5;
}

.empty-feedback,
.side-empty {
  margin: 0;
  padding: 18px;
  color: #746a5f;
  background: #fff7e6;
  border: 1px dashed rgba(87, 58, 26, 0.18);
  border-radius: 8px;
}

.round-result-list {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
}

.round-result-list span {
  display: grid;
  gap: 6px;
  min-height: 92px;
  padding: 14px;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
}

.round-result-list small,
.round-result-list em {
  color: #746a5f;
  font-style: normal;
}

.round-result-list strong {
  overflow-wrap: anywhere;
  color: #2b1d10;
  font-size: 18px;
}

.locked-card {
  max-width: none;
}

.locked-card h2 {
  margin: 18px 0 10px;
  overflow-wrap: anywhere;
  font-size: 30px;
}

.locked-meta {
  margin-top: 20px;
}

.locked-timeline {
  margin-top: 24px;
  padding: 18px 20px;
  background: #fffdf7;
  border: 1px solid rgba(87, 58, 26, 0.1);
  border-radius: 8px;
}

.locked-timeline h3 {
  margin: 0 0 16px;
  color: #6b4710;
  font-size: 15px;
}

.timeline-list {
  display: grid;
  gap: 0;
  margin: 0;
  padding: 0;
  list-style: none;
}

.timeline-step {
  position: relative;
  display: grid;
  grid-template-columns: 20px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
  padding-bottom: 18px;
}

.timeline-step:last-child {
  padding-bottom: 0;
}

.timeline-step:not(:last-child)::before {
  content: '';
  position: absolute;
  left: 8px;
  top: 22px;
  bottom: 2px;
  width: 2px;
  background: rgba(87, 58, 26, 0.14);
}

.timeline-step.done:not(:last-child)::before {
  background: rgba(61, 125, 80, 0.4);
}

.step-mark {
  position: relative;
  z-index: 1;
  display: grid;
  place-items: center;
  width: 18px;
  height: 18px;
  margin-top: 2px;
  background: #fffdf7;
  border: 2px solid #d5c6ad;
  border-radius: 50%;
}

.timeline-step.done .step-mark {
  background: #3d7d50;
  border-color: #3d7d50;
}

.timeline-step.done .step-mark::after {
  content: '';
  width: 4px;
  height: 8px;
  margin-top: -3px;
  border: solid #fff6df;
  border-width: 0 2px 2px 0;
  transform: rotate(45deg);
}

.timeline-step.current .step-mark {
  border-color: #c98a1f;
  box-shadow: 0 0 0 4px rgba(201, 138, 31, 0.16);
}

.timeline-step.current .step-mark::after {
  content: '';
  width: 7px;
  height: 7px;
  background: #c98a1f;
  border-radius: 50%;
}

.step-body {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.step-body strong {
  color: #2b1d10;
  font-size: 15px;
  font-weight: 800;
  line-height: 1.4;
}

.step-body small {
  color: #746a5f;
  font-size: 13px;
  line-height: 1.5;
}

.timeline-step.pending .step-body strong {
  color: #9b917f;
}

.timeline-step.current .step-body strong {
  color: #a35f10;
}

.empty-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  margin-top: 18px;
}

.empty-actions a {
  color: #2b1d10;
  background: #e1a23d;
}

@media (max-width: 1120px) {
  .result-workbench,
  .result-overview-head,
  .result-outcome-grid,
  .round-result-list {
    grid-template-columns: 1fr;
  }

  .result-sidebar {
    position: static;
    max-height: none;
  }

  .result-actions {
    justify-content: flex-start;
    min-width: 0;
  }
}

@media (max-width: 720px) {
  .result-hero,
  .result-stats,
  .entry-meta,
  .filter-tabs {
    grid-template-columns: 1fr;
  }

  .result-hero h1,
  .summary-title h2 {
    font-size: 30px;
  }

  .feedback-head,
  .section-heading {
    align-items: stretch;
    flex-direction: column;
  }

  .feedback-head > span {
    align-self: flex-start;
  }
}
</style>
