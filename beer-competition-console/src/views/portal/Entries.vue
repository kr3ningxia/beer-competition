<template>
  <div class="entries-page">
    <section class="toolbar brewer-card">
      <div>
        <h2 class="portal-section-title">我的酒款</h2>
        <p>按酒款查看报名记录，并处理支付、现场标签、样品入库和结果</p>
      </div>
      <div class="toolbar-actions">
        <el-input v-model="keyword" placeholder="搜索酒名 / 作品编号" clearable />
        <el-select v-model="statusFilter" placeholder="状态" clearable>
          <el-option v-for="item in statusOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </div>
    </section>

    <section v-if="activeCompetitionFilter" class="filter-context brewer-card">
      <span>当前查看</span>
      <strong>{{ activeCompetitionFilter.name }}</strong>
      <button type="button" @click="clearCompetitionFilter">查看全部酒款</button>
    </section>

    <section class="entry-grid">
      <article
        v-for="entry in filteredEntries"
        :key="entry.id"
        class="entry-card"
        role="button"
        tabindex="0"
        @click="selectEntry(entry)"
        @keydown.enter.prevent="selectEntry(entry)"
        @keydown.space.prevent="selectEntry(entry)"
      >
        <div class="label-top">
          <span :class="['label-chip', `tone-${entryStatusMeta[entry.status].tone}`]">
            {{ entryStatusMeta[entry.status].label }}
          </span>
          <span class="abv">{{ formatAbvValue(entry.abv) }}</span>
        </div>
        <div class="competition-line">{{ competitionName(entry.competitionId) }}</div>
        <h3>{{ entry.name }}</h3>
        <p>{{ entry.categoryName }} · {{ entry.style }}</p>
        <div class="meta-grid">
          <span>
            <small>ABV</small>
            <strong>{{ formatAbvWithUnit(entry.abv) }}</strong>
          </span>
          <span>
            <small>报名费</small>
            <strong>{{ formatCurrency(entryPayAmount(entry)) }}</strong>
          </span>
          <span>
            <small>支付</small>
            <strong>{{ paymentStatusText(entry) }}</strong>
          </span>
        </div>
        <div class="uuid-band">
          <span v-if="entry.shortCode">作品编号 {{ entry.shortCode }}</span>
          <span v-else>作品编号待生成</span>
          <el-button size="small" text @click.stop="selectEntry(entry)">详情</el-button>
        </div>
        <div class="card-actions" @click.stop>
          <RouterLink v-if="cardPrimaryAction(entry).to" :to="cardPrimaryAction(entry).to">
            {{ cardPrimaryAction(entry).label }}
          </RouterLink>
          <button v-else class="primary-card-action" type="button" @click="selectEntry(entry)">
            {{ cardPrimaryAction(entry).label }}
          </button>
          <el-dropdown trigger="click" @command="(command) => handleMoreCommand(command, entry)">
            <button class="more-action" type="button">更多</button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="detail">查看酒款资料</el-dropdown-item>
                <el-dropdown-item command="update" :disabled="!entry.canUpdateInfo">修改报名资料</el-dropdown-item>
                <el-dropdown-item command="event">赛事详情</el-dropdown-item>
                <el-dropdown-item v-if="canSubmitCompetitionEntry(entry)" command="submit">再报一款酒</el-dropdown-item>
                <el-dropdown-item v-if="entry.canCancel" command="cancel">取消报名</el-dropdown-item>
                <el-dropdown-item v-if="isEntryRefundActive(entry)" command="refund">查看退款进度</el-dropdown-item>
                <el-dropdown-item v-else-if="entry.canRequestRefund" command="refund">申请退款</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </article>
    </section>

    <el-drawer v-model="drawerVisible" size="520px" class="entry-drawer" :with-header="false">
      <div v-if="selectedEntry" class="drawer-body">
        <div class="drawer-label">
          <span :class="['label-chip', `tone-${entryStatusMeta[selectedEntry.status].tone}`]">
            {{ entryStatusMeta[selectedEntry.status].label }}
          </span>
          <h2>{{ selectedEntry.name }}</h2>
          <p>作品编号 {{ selectedEntry.shortCode || '待生成' }}</p>
        </div>

        <section class="drawer-section">
          <h3>关联赛事</h3>
          <div class="linked-event">
            <strong>{{ competitionName(selectedEntry.competitionId) }}</strong>
            <div class="linked-event-actions">
              <RouterLink :to="`/portal/events/${selectedEntry.competitionId}`">进入赛事详情</RouterLink>
              <RouterLink
                v-if="canSubmitCompetitionEntry(selectedEntry)"
                :to="`/portal/submit?competitionId=${selectedEntry.competitionId}`"
              >
                再报一款酒
              </RouterLink>
            </div>
          </div>
        </section>

        <section class="drawer-section">
          <h3>报名信息</h3>
          <dl>
            <div><dt>投递组别</dt><dd>{{ selectedEntry.categoryName }}</dd></div>
            <div><dt>基础风格</dt><dd>{{ selectedEntry.style }}</dd></div>
            <div><dt>ABV</dt><dd>{{ formatAbvWithUnit(selectedEntry.abv) }}</dd></div>
            <div><dt>作品编号</dt><dd>{{ selectedEntry.shortCode }}</dd></div>
            <div><dt>提交时间</dt><dd>{{ selectedEntry.submittedAt }}</dd></div>
            <div><dt>支付状态</dt><dd>{{ paymentStatusText(selectedEntry) }}</dd></div>
            <div v-if="selectedEntry.refundStatus"><dt>退款状态</dt><dd>{{ refundStatusText(selectedEntry.refundStatus, selectedEntry) }}</dd></div>
            <div><dt>入库状态</dt><dd>{{ isStored(selectedEntry) ? '已入库' : '待入库' }}</dd></div>
          </dl>
          <p v-if="!selectedEntry.canUpdateInfo && selectedEntry.updateInfoDisabledReason" class="edit-lock-note">
            {{ selectedEntry.updateInfoDisabledReason }}
          </p>
        </section>

        <section class="drawer-section">
          <h3>评审可见信息预览</h3>
          <div class="anonymous-preview">
            <strong>{{ selectedEntry.categoryName }} · {{ selectedEntry.style }}</strong>
            <p>{{ selectedEntry.categoryName }} · {{ selectedEntry.style }} · {{ formatAbvWithUnit(selectedEntry.abv) }}</p>
            <ul>
              <li v-for="field in judgeVisibleExtraFields" :key="field.key">
                <span>{{ field.label }}</span>
                <b>{{ field.value }}</b>
              </li>
            </ul>
          </div>
          <p class="privacy-note">评审扫码时隐藏酒名、厂牌和联系人信息</p>
        </section>

        <section class="drawer-section">
          <h3>状态时间线</h3>
          <div class="timeline">
            <div v-for="item in timeline(selectedEntry)" :key="item.label" :class="{ done: item.done }">
              <span />
              <div>
                <strong>{{ item.label }}</strong>
                <p>{{ item.time || item.hint }}</p>
              </div>
            </div>
          </div>
        </section>

        <section class="drawer-section">
          <h3>下一步操作</h3>
          <div class="drawer-actions">
            <RouterLink v-if="cardPrimaryAction(selectedEntry).to" :to="cardPrimaryAction(selectedEntry).to">
              {{ cardPrimaryAction(selectedEntry).label }}
            </RouterLink>
            <button v-else class="primary-card-action" type="button" @click="selectEntry(selectedEntry)">
              {{ cardPrimaryAction(selectedEntry).label }}
            </button>
            <button
              type="button"
              :disabled="!selectedEntry.canUpdateInfo"
              @click="openEditDialog(selectedEntry)"
            >
              修改报名资料
            </button>
            <button v-if="selectedEntry.canRequestRefund" type="button" @click="submitRefundRequest(selectedEntry)">{{ Number(selectedEntry.payment?.amount) === 0 ? '申请退赛' : '申请退款' }}</button>
            <button v-if="selectedEntry.canCancel" type="button" @click="cancelEntryAction(selectedEntry)">取消报名</button>
            <RouterLink :to="`/portal/events/${selectedEntry.competitionId}`">赛事详情</RouterLink>
            <RouterLink
              v-if="canSubmitCompetitionEntry(selectedEntry)"
              :to="`/portal/submit?competitionId=${selectedEntry.competitionId}`"
            >
              再报一款酒
            </RouterLink>
            <RouterLink v-if="isEntryResultPublished(selectedEntry)" :to="entryResultPath(selectedEntry)">查看这款酒的结果</RouterLink>
          </div>
          <p v-if="!selectedEntry.canCancel && selectedEntry.status === 'PENDING_PAYMENT' && selectedEntry.cancelDisabledReason" class="edit-lock-note">
            {{ selectedEntry.cancelDisabledReason }}
          </p>
        </section>
      </div>
    </el-drawer>

    <el-dialog
      v-model="editDialogVisible"
      title="修改报名资料"
      width="640px"
      class="entry-edit-dialog"
      :close-on-click-modal="!savingEdit"
    >
      <el-form
        ref="editFormRef"
        :model="editForm"
        :rules="editFormRules"
        :disabled="savingEdit"
        label-position="top"
        class="entry-edit-form"
      >
        <section class="locked-category">
          <span>投递组别</span>
          <strong>{{ selectedEntry?.categoryName || '-' }}</strong>
          <p>组别不支持修改。如需修改，请退款后重新报名。</p>
        </section>

        <el-form-item label="酒款名称" prop="name">
          <el-input v-model.trim="editForm.name" placeholder="请填写酒款名称" />
        </el-form-item>

        <div class="edit-form-grid">
          <el-form-item label="基础风格" prop="style">
            <el-select v-model="editForm.style" filterable disabled placeholder="请选择或搜索基础风格">
              <el-option
                v-for="item in editCompetition?.styles || []"
                :key="item.id || item.name"
                :label="styleLabel(item)"
                :value="item.name"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="ABV" prop="abv">
            <el-input
              v-model.trim="editForm.abv"
              inputmode="decimal"
              placeholder="请填写酒精度"
              @blur="editForm.abv = normalizeAbvInput(editForm.abv)"
            >
              <template #suffix>
                <span class="abv-input-suffix">%</span>
              </template>
            </el-input>
          </el-form-item>
        </div>

        <section v-if="editConfiguredFields.length" class="edit-extra-section">
          <h4>补充信息</h4>
          <div class="edit-extra-grid">
            <el-form-item
              v-for="field in editConfiguredFields"
              :key="field.fieldKey"
              :label="field.fieldLabel"
              :prop="`extraFields.${field.fieldKey}`"
              class="edit-extra-field"
            >
              <template #label>
                <span class="field-label">
                  <span>{{ field.fieldLabel }}</span>
                  <em v-if="field.required">必填</em>
                </span>
              </template>

              <el-input
                v-if="field.fieldType === 'textarea'"
                v-model.trim="editForm.extraFields[field.fieldKey]"
                type="textarea"
                :rows="4"
                maxlength="255"
                show-word-limit
                placeholder="选填"
              />
              <el-input-number
                v-else-if="field.fieldType === 'number'"
                v-model="editForm.extraFields[field.fieldKey]"
                :min="0"
                controls-position="right"
                placeholder="请输入数字"
              />
              <el-select
                v-else-if="field.fieldType === 'select'"
                v-model="editForm.extraFields[field.fieldKey]"
                placeholder="请选择"
              >
                <el-option v-for="option in field.options" :key="option" :label="option" :value="option" />
              </el-select>
              <el-select
                v-else-if="field.fieldType === 'multi_select'"
                v-model="editForm.extraFields[field.fieldKey]"
                multiple
                collapse-tags
                collapse-tags-tooltip
                placeholder="请选择，可多选"
              >
                <el-option v-for="option in field.options" :key="option" :label="option" :value="option" />
              </el-select>
              <el-input
                v-else
                v-model.trim="editForm.extraFields[field.fieldKey]"
                maxlength="255"
                show-word-limit
                :placeholder="field.helpText || '请填写'"
              />
              <p v-if="field.helpText" class="field-help">{{ field.helpText }}</p>
            </el-form-item>
          </div>
        </section>
      </el-form>

      <template #footer>
        <div class="edit-dialog-actions">
          <el-button :disabled="savingEdit" @click="editDialogVisible = false">取消</el-button>
          <el-button type="primary" :loading="savingEdit" @click="saveEntryEdit">保存修改</el-button>
        </div>
      </template>
    </el-dialog>

    <el-dialog
      v-model="refundDialogVisible"
      :title="refundPreview && Number(refundPreview.refundAmount) === 0 ? '申请退赛' : '申请退款'"
      width="520px"
      class="refund-confirm-dialog"
      align-center
      :close-on-click-modal="!refunding"
    >
      <div class="refund-confirm-body">
        <div v-if="refundPreview" class="refund-preview-summary">
          <p v-if="refundTierActive">退款前累计 {{ refundPreview.activeEntryCountBefore }} 款，退款后剩余 {{ refundPreview.activeEntryCountAfter }} 款</p>
          <p v-if="refundPreview.relatedGifts?.length" class="refund-related-gifts">同时取消赠送酒款 {{ refundPreview.relatedGifts.map((gift) => gift.name).join('、') }}</p>
          <p>本次退款金额：<strong>{{ formatCurrency(refundPreview.refundAmount) }}</strong></p>
          <p v-if="refundTierActive" class="refund-pricing-note">计价说明：按当前累计档位的单价退还</p>
          <el-popover v-if="Number(refundPreview.refundAmount) > 0" placement="bottom-end" :width="360" trigger="click" popper-class="refund-rules-popper">
            <template #reference>
              <button class="refund-hint-marker" type="button" aria-label="查看退款说明">?</button>
            </template>
            <div class="refund-rules">
              <h4>退款说明</h4>
              <ul>
                <li v-if="refundTierRuleText">{{ refundTierRuleText }}</li>
                <li>报名截止前可提交退款申请，截止后不再受理。</li>
                <li v-if="isManualReviewRefund">需主办方审核通过后处理，审核期间报名与酒标仍然有效。</li>
                <li v-if="pendingRefundEntry && isWechatQrRefund(pendingRefundEntry)">微信支付原路退回，一般 1–3 个工作日到账。</li>
                <li v-else>银行转账报名由主办方确认后退款，以实际到账为准。</li>
                <li>退款完成后该酒款报名取消、酒标同时作废，不可撤回。</li>
              </ul>
            </div>
          </el-popover>
        </div>
        <el-input
          v-model.trim="refundForm.reason"
          class="refund-reason-input"
          placeholder="退款原因（选填，将同步给主办方）"
          maxlength="200"
          clearable
        />
      </div>
      <template #footer>
        <div class="refund-dialog-actions">
          <el-button class="refund-cancel-button" :disabled="refunding" @click="refundDialogVisible = false">返回</el-button>
          <el-button
            class="refund-edit-button"
            :disabled="refunding || !pendingRefundEntry?.canUpdateInfo"
            @click="editEntryFromRefundDialog"
          >
            修改酒款信息
          </el-button>
          <el-button class="refund-confirm-button" :loading="refunding" :disabled="!refundPreview" @click="confirmRefundRequest">{{ refundSubmitLabel }}</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { RouterLink, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  fetchPortalCompetitionDetail,
  fetchPortalCompetitions,
  fetchPortalEntries,
  fetchPortalEntryDetail,
  requestPortalEntryRefund,
  fetchPortalEntryRefundPreview,
  updatePortalEntry,
  cancelPortalEntry,
  fetchPortalEntryCancelPreview,
} from '@/api/portal'
import { formatAbvValue, formatAbvWithUnit, isValidAbvInput, normalizeAbvInput } from '@/utils/formatters'
import { canSubmitEntry, entryPayAmount, entryPrimaryAction, entryResultPath, entryStatusMeta, isEntryRefundActive, isEntryRefunded, isEntryResultPublished } from './portalViewModels'

const router = useRouter()
const route = useRoute()
const keyword = ref('')
const statusFilter = ref('')
const drawerVisible = ref(false)
const selectedEntry = ref(null)
const entries = ref([])
const competitions = ref([])
const editDialogVisible = ref(false)
const editFormRef = ref(null)
const editCompetition = ref(null)
const savingEdit = ref(false)
const refundDialogVisible = ref(false)
const refunding = ref(false)
const pendingRefundEntry = ref(null)
const DEFAULT_REFUND_REASON = '主动退赛'
const refundForm = reactive({
  reason: '',
})
const refundPreview = ref(null)
const editForm = reactive({
  name: '',
  style: '',
  abv: '',
  extraFields: {},
})
const currencyFormatter = new Intl.NumberFormat('zh-CN', {
  style: 'currency',
  currency: 'CNY',
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
})

const statusOptions = Object.entries(entryStatusMeta).map(([value, meta]) => ({ value, label: meta.label }))
const isManualReviewRefund = computed(() => pendingRefundEntry.value?.refundApprovalMode === 'MANUAL_REVIEW')
const refundTierActive = computed(() => Boolean(refundPreview.value?.tierPricingActive))
const refundSubmitLabel = computed(() => {
  if (refundPreview.value && Number(refundPreview.value.refundAmount) === 0) return '确认退赛'
  return isManualReviewRefund.value ? '提交退款申请' : '确认退款'
})
const refundTierRuleText = computed(() => {
  const preview = refundPreview.value
  if (!preview?.tierPricingActive) return ''
  return `阶梯价按累计款数计价，退款金额取退 1 款前后的合计差额：`
    + `${preview.activeEntryCountBefore} 款 ${formatCurrency(preview.totalAmountBeforeRefund)} → `
    + `${preview.activeEntryCountAfter} 款 ${formatCurrency(preview.totalAmountAfterRefund)}，`
    + `差额 ${formatCurrency(preview.refundAmount)}。退款金额与所退酒款无关，剩余酒款价格不变。`
})
const competitionMap = computed(() => new Map(competitions.value.map((competition) => [competition.id, competition])))
const editConfiguredFields = computed(() => normalizeEntryFields(editCompetition.value?.entryFields || []))
const judgeVisibleExtraFields = computed(() => {
  const competition = competitionMap.value.get(selectedEntry.value?.competitionId)
  const visibleKeys = new Set(normalizeEntryFields(competition?.entryFields || [])
    .filter((field) => field.visibleToJudges)
    .map((field) => field.fieldKey))
  return (selectedEntry.value?.extraFields || []).filter((field) => visibleKeys.has(field.key))
})
const editFormRules = computed(() => {
  const rules = {
    name: [{ required: true, message: '请填写酒款名称', trigger: 'blur' }],
    style: [{ required: true, message: '请选择基础风格', trigger: 'change' }],
    abv: [
      {
        validator: (_rule, value, callback) => {
          if (isValidAbvInput(value)) {
            callback()
            return
          }
          callback(new Error('请填写 0-99.99 之间的 ABV，最多两位小数'))
        },
        trigger: ['blur', 'change'],
      },
    ],
  }
  editConfiguredFields.value.forEach((field) => {
    if (!field.required) return
    rules[`extraFields.${field.fieldKey}`] = [
      {
        validator: (_rule, value, callback) => {
          if (hasFieldValue(value)) {
            callback()
            return
          }
          callback(new Error(`请填写${field.fieldLabel}`))
        },
        trigger: field.fieldType === 'text' || field.fieldType === 'textarea' ? 'blur' : 'change',
      },
    ]
  })
  return rules
})
const routeCompetitionId = computed(() => route.query.competitionId ? Number(route.query.competitionId) : null)
const routeEntryId = computed(() => route.query.entryId ? Number(route.query.entryId) : null)
const activeCompetitionFilter = computed(() => {
  if (!routeCompetitionId.value) return null
  const competition = competitionMap.value.get(routeCompetitionId.value)
  if (competition) return competition
  const entry = entries.value.find((item) => item.competitionId === routeCompetitionId.value)
  return entry ? { id: entry.competitionId, name: entry.competitionName } : null
})

const filteredEntries = computed(() => {
  const word = keyword.value.trim().toLowerCase()
  return entries.value.filter((entry) => {
    const hitCompetition = !routeCompetitionId.value || entry.competitionId === routeCompetitionId.value
    const hitStatus = !statusFilter.value || entry.status === statusFilter.value
    const hitWord = !word || `${entry.name} ${entry.uuid} ${entry.shortCode}`.toLowerCase().includes(word)
    return hitCompetition && hitStatus && hitWord
  })
})

async function selectEntry(entry) {
  ensureEntryQuery(entry)
  selectedEntry.value = await fetchPortalEntryDetail(entry.id)
  drawerVisible.value = true
}

async function openEntryFromQuery() {
  if (!routeEntryId.value || !entries.value.length) return
  if (selectedEntry.value?.id === routeEntryId.value && drawerVisible.value) return
  const matched = entries.value.find((entry) => entry.id === routeEntryId.value)
  if (!matched) return
  if (!routeCompetitionId.value) {
    router.replace({
      path: '/portal/entries',
      query: { ...route.query, competitionId: matched.competitionId, entryId: matched.id },
    })
  }
  selectedEntry.value = await fetchPortalEntryDetail(matched.id)
  drawerVisible.value = true
}

function ensureEntryQuery(entry) {
  const nextQuery = {
    ...route.query,
    competitionId: route.query.competitionId || entry.competitionId,
    entryId: entry.id,
  }
  router.replace({ path: '/portal/entries', query: nextQuery })
}

function clearEntryQuery() {
  if (!route.query.entryId) return
  const query = { ...route.query }
  delete query.entryId
  router.replace({ path: '/portal/entries', query })
}

function clearCompetitionFilter() {
  keyword.value = ''
  statusFilter.value = ''
  selectedEntry.value = null
  drawerVisible.value = false
  router.replace('/portal/entries')
}

function competitionName(competitionId) {
  return entries.value.find((entry) => entry.competitionId === competitionId)?.competitionName || '未关联赛事'
}

function primaryAction(entry) {
  return entryPrimaryAction(entry)
}

function cardPrimaryAction(entry) {
  const action = primaryAction(entry)
  if (!entry || action.to === '/portal/entries' || ['查看参赛进度', '查看酒款资料'].includes(action.label)) {
    return { label: '查看酒款资料', to: '' }
  }
  return action
}

function canSubmitCompetitionEntry(entry) {
  return canSubmitEntry(competitionMap.value.get(entry?.competitionId))
}

function handleMoreCommand(command, entry) {
  if (command === 'detail') {
    selectEntry(entry)
    return
  }
  if (command === 'update') {
    openEditDialog(entry)
    return
  }
  if (command === 'event') {
    router.push(`/portal/events/${entry.competitionId}`)
    return
  }
  if (command === 'submit') {
    router.push(`/portal/submit?competitionId=${entry.competitionId}`)
    return
  }
  if (command === 'refund') {
    submitRefundRequest(entry)
  }
  if (command === 'cancel') {
    cancelEntryAction(entry)
  }
}

async function cancelEntryAction(entry) {
  let preview
  try {
    preview = await fetchPortalEntryCancelPreview(entry.id)
  } catch (error) {
    ElMessage.warning(error?.message || '无法获取订单金额，请稍后重试')
    return
  }
  const remaining = preview.remainingCount
  const free = remaining > 0 && Number(preview.remainingAmount) === 0
  const copy = free
    ? `取消「${entry.name}」后，剩余 ${remaining} 款免付并确认报名。`
    : remaining > 0
      ? `取消「${entry.name}」后，剩余 ${remaining} 款，整单应付 ${formatCurrency(preview.remainingAmount)}。原支付码将失效。`
      : '取消后本次报名将关闭。'
  try {
    await ElMessageBox.confirm(copy, '确认取消报名？', {
      confirmButtonText: '确认取消',
      cancelButtonText: '返回',
      type: 'warning',
      customClass: 'entry-action-dialog',
    })
  } catch {
    return
  }
  try {
    const updated = await cancelPortalEntry(entry.id, preview.remainingAmount)
    entries.value = await fetchPortalEntries()
    if (selectedEntry.value?.id === entry.id) selectedEntry.value = updated
    const left = Number(updated?.payment?.paymentOrderMemberCount || 0)
    if (left > 0 && updated?.payment?.paymentOrderStatus === 'PAID') {
      ElMessage.success('已取消该酒款，其余免付酒款已确认报名')
    } else if (left > 0) {
      ElMessage.success(`已取消报名；整单剩余 ${left} 款待支付，应付 ${formatCurrency(updated?.payment?.paymentOrderAmount)}`)
    } else {
      ElMessage.success('已取消报名，本次报名已关闭')
    }
  } catch (error) {
    ElMessage.warning(error?.message || '取消报名失败')
  }
}

async function openEditDialog(entry) {
  const detail = selectedEntry.value?.id === entry.id
    ? selectedEntry.value
    : await fetchPortalEntryDetail(entry.id)
  selectedEntry.value = detail
  if (!detail?.canUpdateInfo) {
    ElMessage.warning(detail?.updateInfoDisabledReason || '当前酒款不能修改资料')
    return
  }
  try {
    editCompetition.value = competitionMap.value.get(detail.competitionId) || await fetchPortalCompetitionDetail(detail.competitionId)
    resetEditForm(detail)
    editDialogVisible.value = true
    await nextTick()
    editFormRef.value?.clearValidate()
  } catch (error) {
    ElMessage.warning(error?.message || '报名配置加载失败')
  }
}

function resetEditForm(entry) {
  editForm.name = entry?.name || ''
  editForm.style = entry?.style || ''
  editForm.abv = entry?.abv === null || entry?.abv === undefined ? '' : String(entry.abv)
  const valueByKey = new Map((entry?.extraFields || []).map((field) => [field.key, field.value]))
  editForm.extraFields = Object.fromEntries(editConfiguredFields.value.map((field) => {
    const rawValue = valueByKey.get(field.fieldKey)
    return [field.fieldKey, normalizeExistingFieldValue(field, rawValue)]
  }))
}

function normalizeExistingFieldValue(field, value) {
  if (field.fieldType === 'multi_select') {
    if (Array.isArray(value)) return value
    if (!hasFieldValue(value)) return []
    return String(value).split('、').map((item) => item.trim()).filter(Boolean)
  }
  if (field.fieldType === 'number') {
    if (!hasFieldValue(value)) return null
    const number = Number(value)
    return Number.isNaN(number) ? null : number
  }
  return value ?? ''
}

async function saveEntryEdit() {
  if (!selectedEntry.value || savingEdit.value) return
  const valid = await editFormRef.value?.validate().catch(() => false)
  if (!valid) {
    ElMessage.warning('请先补全报名资料')
    return
  }
  savingEdit.value = true
  try {
    const detail = await updatePortalEntry(selectedEntry.value.id, {
      name: editForm.name,
      style: editForm.style,
      abv: Number(normalizeAbvInput(editForm.abv)),
      extraFields: editForm.extraFields,
    })
    selectedEntry.value = detail
    entries.value = await fetchPortalEntries()
    editDialogVisible.value = false
    ElMessage.success('报名资料已更新')
  } catch (error) {
    ElMessage.warning(error?.message || '报名资料保存失败')
  } finally {
    savingEdit.value = false
  }
}

function timeline(entry) {
  const resultPublished = isEntryResultPublished(entry)
  const items = [
    { label: '提交资料', time: entry.submittedAt, done: true },
    { label: '支付报名费', hint: entry.paymentStatus === 'PAID' ? '已支付' : '待支付', done: entry.paymentStatus === 'PAID' },
    { label: '标签下载', hint: entry.canDownloadLabel ? '已生成现场标签' : '支付成功后开放下载', done: entry.canDownloadLabel },
    { label: '样品入库', hint: isStored(entry) ? '已入库' : '等待组委会确认入库', done: isStored(entry) },
    { label: '结果发布', hint: resultPublished ? '结果已发布' : '等待组委会发布结果', done: resultPublished },
  ]
  if (entry.refundStatus) {
    items.splice(2, 0, {
      label: isEntryRefunded(entry) ? '退款完成' : '退款申请',
      hint: isEntryRefunded(entry) ? '报名已取消' : '等待退款结果',
      time: entry.refundProcessedAt || entry.refundRequestedAt,
      done: isEntryRefunded(entry),
    })
  }
  return items
}

function isStored(entry) {
  return entry?.stored || entry?.status === 'STORED' || isEntryResultPublished(entry)
}

function normalizeEntryFields(fields = []) {
  return fields
    .map((field, index) => {
      if (typeof field === 'string') {
        return {
          fieldKey: `legacy_${index}`,
          fieldLabel: field,
          fieldType: 'text',
          helpText: '',
          options: [],
          required: false,
          visibleToJudges: true,
          sortOrder: index,
        }
      }
      return {
        fieldKey: field.fieldKey || `custom_${index}`,
        fieldLabel: field.fieldLabel || field.label || `补充字段 ${index + 1}`,
        fieldType: field.fieldType || field.type || 'text',
        helpText: field.helpText || '',
        options: Array.isArray(field.options) ? field.options : [],
        required: Boolean(field.required),
        visibleToJudges: field.visibleToJudges !== false,
        sortOrder: Number(field.sortOrder ?? index),
      }
    })
    .sort((a, b) => a.sortOrder - b.sortOrder)
}

function hasFieldValue(value) {
  if (Array.isArray(value)) {
    return value.length > 0
  }
  return value !== null && value !== undefined && String(value).trim() !== ''
}

function styleLabel(item) {
  return item?.styleCode ? `${item.styleCode} ${item.name}` : item?.name
}

function formatCurrency(value) {
  if (value === null || value === undefined || value === '') return '¥0'
  return currencyFormatter.format(Number(value))
}

function paymentStatusText(entry) {
  if (entry?.refundStatus === 'REQUESTED') return '待组委会审核'
  if (entry?.refundStatus === 'APPROVED' && isWechatQrRefund(entry)) return '待主办方确认退款'
  if (entry?.refundStatus === 'APPROVED' && isManualRefundPayment(entry)) return '待银行卡退款'
  if (isEntryRefundActive(entry)) return '退款处理中'
  if (isEntryRefunded(entry)) return '已退款'
  if (entry?.refundStatus === 'FAILED') return '退款失败'
  if (entry?.refundStatus === 'REJECTED') return '退款已驳回'
  if (entry?.paymentStatus === 'PAID') return '已支付'
  if (entry?.paymentStatus === 'CANCELED') return '已取消'
  return '待支付'
}

function refundStatusText(status, entry) {
  if (status === 'APPROVED' && isWechatQrRefund(entry)) return '待主办方确认退款'
  if (status === 'APPROVED') return isManualRefundPayment(entry) ? '待银行卡退款' : '准备提交微信退款'
  if (status === 'PROCESSING') return isManualRefundPayment(entry) ? '银行卡退款处理中' : '微信退款处理中'
  return {
    REQUESTED: '待组委会审核',
    APPROVED: '退款处理中',
    SUCCESS: '已退款',
    FAILED: '退款失败',
    REJECTED: '已驳回',
  }[status] || status || '-'
}

async function submitRefundRequest(entry) {
  if (isEntryRefundActive(entry)) {
    router.push(`/portal/fulfillment?entryId=${entry.id}${entry.registrationBatchId ? `&batchId=${entry.registrationBatchId}` : ''}`)
    return
  }
  if (!entry?.canRequestRefund) {
    ElMessage.warning(refundUnavailableText(entry))
    return
  }
  pendingRefundEntry.value = entry
  refundForm.reason = ''
  refundPreview.value = null
  refundDialogVisible.value = true
  try {
    refundPreview.value = await fetchPortalEntryRefundPreview(entry.id)
  } catch (error) {
    refundDialogVisible.value = false
    ElMessage.warning(error?.message || '退款金额计算失败，请稍后重试')
  }
}

function editEntryFromRefundDialog() {
  const entry = pendingRefundEntry.value
  refundDialogVisible.value = false
  if (entry) {
    openEditDialog(entry)
  }
}

async function confirmRefundRequest() {
  const entry = pendingRefundEntry.value
  if (!entry?.canRequestRefund || refunding.value) return
  refunding.value = true
  try {
    const reason = refundForm.reason.trim() || DEFAULT_REFUND_REASON
    const detail = await requestPortalEntryRefund(entry.id, {
      reason,
      relatedGiftEntryIds: (refundPreview.value?.relatedGifts || []).map((gift) => gift.id),
      expectedRefundAmount: refundPreview.value?.refundAmount,
    })
    refundDialogVisible.value = false
    ElMessage.success(Number(refundPreview.value?.refundAmount) === 0
      ? (entry.refundApprovalMode === 'MANUAL_REVIEW' ? '退赛申请已提交，等待主办方审核' : '退赛申请已提交')
      : refundSuccessText(entry))
    entries.value = await fetchPortalEntries()
    if (selectedEntry.value?.id === entry.id) selectedEntry.value = detail
  } catch (error) {
    ElMessage.warning(error?.message || '退款申请提交失败')
  } finally {
    refunding.value = false
  }
}

function refundSuccessText(entry) {
  if (entry?.refundApprovalMode === 'MANUAL_REVIEW') return '退款申请已提交，等待主办方审核'
  if (isManualRefundPayment(entry)) return '退款已受理，主办方确认后安排退款'
  return '退款已受理，将原路退回，一般 1–3 个工作日到账'
}

function refundUnavailableText(entry) {
  if (isEntryRefunded(entry)) return '这款酒已完成退款'
  if (entry?.paymentStatus !== 'PAID') return '报名费支付完成后才能申请退款'
  if (entry?.status === 'CANCELED') return '报名已取消，不能申请退款'
  return '报名截止后不能申请退款'
}

function isManualRefundPayment(entry) {
  return ['BANK_TRANSFER', 'MANUAL'].includes(entry?.payment?.payMethod)
}

function isWechatQrRefund(entry) {
  return entry?.payment?.payMethod === 'WECHAT_QR'
}

onMounted(async () => {
  const [entryData, competitionData] = await Promise.all([
    fetchPortalEntries(),
    fetchPortalCompetitions(),
  ])
  entries.value = entryData
  competitions.value = competitionData
  await openEntryFromQuery()
})

watch(routeEntryId, () => {
  openEntryFromQuery()
})

watch(drawerVisible, (visible) => {
  if (!visible) clearEntryQuery()
})
</script>

<style scoped src="./entryActionDialog.css"></style>

<style scoped>
.entries-page {
  display: grid;
  gap: 20px;
}

.toolbar {
  display: flex;
  justify-content: space-between;
  gap: 24px;
  padding: 22px;
}

.toolbar p {
  margin: 0;
  color: #746a5f;
}

.toolbar-actions {
  display: grid;
  grid-template-columns: 260px 150px;
  gap: 12px;
  align-items: center;
}

.filter-context {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 14px 18px;
}

.filter-context span {
  color: #746a5f;
  font-size: 13px;
  font-weight: 700;
}

.filter-context strong {
  color: #2b1d10;
  font-size: 16px;
}

.filter-context button {
  margin-left: auto;
  min-height: 32px;
  padding: 0 12px;
  color: #6b4710;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.14);
  border-radius: 8px;
  font-weight: 800;
  cursor: pointer;
}

.entry-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 18px;
}

.entry-card {
  display: flex;
  flex-direction: column;
  min-height: 290px;
  padding: 20px;
  cursor: pointer;
  color: #2b1d10;
  background:
    linear-gradient(180deg, #fffaf0 0%, #f4dca5 100%),
    repeating-linear-gradient(135deg, rgba(84, 52, 19, 0.05) 0 1px, transparent 1px 9px);
  border: 1px solid rgba(87, 58, 26, 0.16);
  border-radius: 8px;
  box-shadow: 0 16px 34px rgba(83, 51, 17, 0.09);
  transition: transform 0.16s ease, box-shadow 0.16s ease;
}

.entry-card:hover {
  transform: translateY(-3px);
  box-shadow: 0 22px 42px rgba(83, 51, 17, 0.14);
}

.label-top,
.uuid-band {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.abv {
  display: grid;
  place-items: center;
  width: 54px;
  height: 54px;
  color: #fff6df;
  background: #2b1d10;
  border-radius: 50%;
  font-weight: 900;
}

.entry-card h3 {
  min-height: 68px;
  margin: 24px 0 8px;
  font-size: 25px;
  line-height: 1.2;
}

.entry-card p {
  margin: 0;
  color: #746a5f;
}

.competition-line {
  margin-top: 16px;
  color: #8b5c19;
  font-size: 13px;
  font-weight: 800;
  line-height: 1.4;
}

.meta-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 8px;
  margin: 22px 0;
}

.meta-grid span {
  padding: 10px;
  background: rgba(255, 250, 240, 0.52);
  border: 1px solid rgba(87, 58, 26, 0.12);
  border-radius: 8px;
}

.meta-grid small,
.meta-grid strong {
  display: block;
}

.meta-grid small {
  color: #837565;
}

.meta-grid strong {
  margin-top: 5px;
}

.uuid-band {
  margin-top: auto;
  padding-top: 14px;
  border-top: 1px dashed rgba(87, 58, 26, 0.22);
  font-weight: 800;
}

.card-actions,
.drawer-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 14px;
}

.card-actions a,
.card-actions button,
.drawer-actions button,
.drawer-actions a,
.linked-event a {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-height: 34px;
  padding: 0 12px;
  color: #2b1d10;
  background: #e1a23d;
  border: 0;
  border-radius: 8px;
  font-weight: 800;
  text-decoration: none;
  cursor: pointer;
}

.card-actions .primary-card-action,
.drawer-actions .primary-card-action {
  color: #2b1d10;
  background: #e1a23d;
  border: 0;
}

.card-actions .more-action {
  color: #6b4710;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.14);
}

.card-actions a + a,
.card-actions button,
.drawer-actions button,
.drawer-actions a + a,
.linked-event a {
  color: #6b4710;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.14);
}

.drawer-actions button:disabled {
  color: #9d8f7e;
  background: #efe4d3;
  cursor: not-allowed;
}

.drawer-body {
  min-height: 100%;
  padding: 28px;
  color: #2b1d10;
  background: #fff7e6;
}

.drawer-label {
  padding: 22px;
  color: #fff6df;
  background:
    linear-gradient(135deg, #2b1d10, #5a3414),
    repeating-linear-gradient(90deg, rgba(255, 250, 240, 0.07) 0 1px, transparent 1px 12px);
  border-radius: 8px;
}

.drawer-label h2 {
  margin: 18px 0 8px;
  font-size: 30px;
  line-height: 1.15;
}

.drawer-label p {
  margin: 0;
  color: #d8c9ac;
}

.drawer-section {
  margin-top: 22px;
}

.drawer-section h3 {
  margin: 0 0 12px;
  font-size: 18px;
}

dl {
  display: grid;
  gap: 10px;
  margin: 0;
}

.linked-event {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  align-items: center;
  padding: 14px;
  background: #fffdf7;
  border: 1px solid rgba(87, 58, 26, 0.13);
  border-radius: 8px;
}

.linked-event strong {
  line-height: 1.4;
}

.linked-event-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: 8px;
}

dl div {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  padding: 12px 0;
  border-bottom: 1px solid rgba(87, 58, 26, 0.1);
}

dt {
  color: #746a5f;
}

dd {
  margin: 0;
  font-weight: 700;
  text-align: right;
}

.anonymous-preview {
  padding: 18px;
  background: #fffdf7;
  border: 1px solid rgba(87, 58, 26, 0.13);
  border-radius: 8px;
}

.anonymous-preview > strong {
  display: block;
  font-size: 20px;
}

.anonymous-preview ul {
  display: grid;
  gap: 8px;
  padding: 0;
  margin: 14px 0 0;
  list-style: none;
}

.anonymous-preview li {
  display: grid;
  gap: 4px;
}

.anonymous-preview li span,
.privacy-note,
.timeline p {
  color: #746a5f;
}

.anonymous-preview li b {
  line-height: 1.5;
}

.privacy-note {
  margin: 10px 0 0;
  font-size: 13px;
}

.edit-lock-note {
  margin: 10px 0 0;
  padding: 10px 12px;
  color: #7a4e12;
  background: #fff7e6;
  border: 1px dashed rgba(139, 92, 25, 0.24);
  border-radius: 8px;
  font-size: 13px;
  font-weight: 800;
  line-height: 1.5;
}

.timeline {
  display: grid;
  gap: 12px;
}

.timeline > div {
  display: flex;
  gap: 12px;
}

.timeline > div > span {
  width: 12px;
  height: 12px;
  margin-top: 5px;
  background: #d5c6ad;
  border-radius: 50%;
}

.timeline > div.done > span {
  background: #3d7d50;
}

.timeline strong,
.timeline p {
  display: block;
}

.timeline p {
  margin: 4px 0 0;
}

.entry-edit-dialog :deep(.el-dialog) {
  background: #fffaf0;
  border-radius: 8px;
}

.entry-edit-dialog :deep(.el-dialog__header) {
  padding: 22px 24px 8px;
}

.entry-edit-dialog :deep(.el-dialog__title) {
  color: #2b1d10;
  font-size: 21px;
  font-weight: 900;
}

.entry-edit-dialog :deep(.el-dialog__body) {
  padding: 12px 24px 6px;
}

.entry-edit-form {
  display: grid;
  gap: 14px;
}

.entry-edit-form :deep(.el-input__wrapper),
.entry-edit-form :deep(.el-textarea__inner),
.entry-edit-form :deep(.el-select__wrapper),
.entry-edit-form :deep(.el-input-number) {
  width: 100%;
  background: #fffdf7;
  border-radius: 8px;
  box-shadow: 0 0 0 1px rgba(87, 58, 26, 0.14) inset;
}

.entry-edit-form :deep(.el-form-item) {
  margin-bottom: 0;
}

.entry-edit-form :deep(.el-form-item__label) {
  color: #514338;
  font-weight: 800;
}

.locked-category {
  display: grid;
  gap: 4px;
  padding: 14px 16px;
  background: #fff7e6;
  border: 1px solid rgba(87, 58, 26, 0.13);
  border-radius: 8px;
}

.locked-category span {
  color: #8b5c19;
  font-size: 12px;
  font-weight: 900;
}

.locked-category strong {
  color: #2b1d10;
  font-size: 18px;
}

.locked-category p,
.field-help {
  margin: 0;
  color: #746a5f;
  font-size: 13px;
  line-height: 1.55;
}

.edit-form-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.35fr) minmax(150px, 0.65fr);
  gap: 14px;
}

.abv-input-suffix {
  color: #5f4d3d;
  font-weight: 800;
}

.edit-extra-section {
  display: grid;
  gap: 12px;
  padding-top: 4px;
}

.edit-extra-section h4 {
  margin: 0;
  color: #2b1d10;
  font-size: 16px;
}

.edit-extra-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
}

.edit-extra-field:has(textarea) {
  grid-column: 1 / -1;
}

.field-label {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 7px;
  align-items: center;
}

.field-label em {
  display: inline-flex;
  align-items: center;
  min-height: 20px;
  padding: 0 7px;
  color: #8f5100;
  background: #ffe3a6;
  border-radius: 999px;
  font-size: 11px;
  font-style: normal;
  font-weight: 800;
}

.field-help {
  margin-top: 7px;
  font-size: 12px;
}

.edit-dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.edit-dialog-actions :deep(.el-button--primary) {
  border: 0;
  background: linear-gradient(180deg, #d99a30, #a86514);
  font-weight: 900;
}

:global(.refund-confirm-dialog.el-dialog) {
  --el-color-primary: #b87517;
  --el-color-primary-light-5: #e8bc6b;
  background: #fffaf0;
  border-radius: 8px;
}

.refund-confirm-dialog :deep(.el-dialog__header) {
  padding: 22px 24px 8px;
}

.refund-confirm-dialog :deep(.el-dialog__title) {
  color: #2b1d10;
  font-size: 21px;
  font-weight: 900;
}

.refund-confirm-dialog :deep(.el-dialog__body) {
  padding: 12px 24px 6px;
}

.refund-confirm-body {
  display: grid;
  gap: 14px;
}

.refund-preview-summary {
  position: relative;
  display: grid;
  gap: 6px;
  padding-right: 30px;
  font-size: 14px;
}

.refund-preview-summary p {
  margin: 0;
}

.refund-related-gifts {
  color: #66513e;
  overflow-wrap: anywhere;
}

.refund-preview-summary strong {
  color: #8f5100;
  font-size: 18px;
}

.refund-pricing-note {
  margin-top: 6px;
  color: #8b7b67;
  font-size: 13px;
}

.refund-hint-marker {
  position: absolute;
  top: 0;
  right: 0;
  display: inline-grid;
  width: 18px;
  height: 18px;
  padding: 0;
  place-items: center;
  color: #80694d;
  border: 1px solid rgba(87, 58, 26, 0.22);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.52);
  cursor: help;
  font-size: 12px;
  line-height: 1;
}

.refund-hint-marker:hover,
.refund-hint-marker:focus-visible {
  color: #4a321b;
  border-color: rgba(87, 58, 26, 0.5);
  outline: none;
}

:global(.refund-rules-popper.el-popper) {
  background: #fffaf0;
  border: 1px solid rgba(87, 58, 26, 0.16);
  box-shadow: 0 12px 32px rgba(43, 29, 16, 0.18);
}

:global(.refund-rules-popper .el-popper__arrow::before) {
  background: #fffaf0;
  border-color: rgba(87, 58, 26, 0.16);
}

:global(.refund-rules h4) {
  margin: 0 0 8px;
  color: #2b1d10;
  font-size: 14px;
  font-weight: 900;
}

:global(.refund-rules ul) {
  display: grid;
  gap: 6px;
  margin: 0;
  padding-left: 16px;
  color: #6f6252;
  font-size: 13px;
  line-height: 1.7;
}

:global(.refund-rules li) {
  list-style: disc;
}

.refund-reason-input :deep(.el-input__wrapper) {
  background: #fffdf7;
  border-radius: 8px;
  box-shadow: 0 0 0 1px rgba(87, 58, 26, 0.14) inset;
}

.refund-reason-input :deep(.el-input__inner::placeholder) {
  color: #a99b89;
}

.refund-dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 10px;
}

.refund-confirm-button {
  --el-button-text-color: #2b1d10;
  --el-button-bg-color: #e1a23d;
  --el-button-border-color: #d69328;
  --el-button-hover-text-color: #2b1d10;
  --el-button-hover-bg-color: #edb556;
  --el-button-hover-border-color: #d69328;
  --el-button-active-text-color: #2b1d10;
  --el-button-active-bg-color: #d69328;
  --el-button-active-border-color: #c48218;
  --el-button-disabled-text-color: #75634e;
  --el-button-disabled-bg-color: #f1e4cc;
  --el-button-disabled-border-color: #e5d4b6;
  font-weight: 900;
}

.refund-cancel-button,
.refund-edit-button {
  color: #6f6252;
  background: rgba(255, 253, 248, 0.72);
  border-color: rgba(87, 58, 26, 0.12);
  font-weight: 900;
}

.refund-cancel-button:enabled:hover,
.refund-edit-button:enabled:hover {
  color: #6f6252;
  background: #fffdf8;
  border-color: rgba(87, 58, 26, 0.18);
}

:global(.entry-drawer.el-drawer) {
  width: min(520px, 100vw) !important;
  max-width: 100vw;
}

:global(.entry-drawer .el-drawer__body) {
  overscroll-behavior: contain;
}

@media (max-width: 1180px) {
  .entry-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 780px) {
  .toolbar,
  .toolbar-actions {
    grid-template-columns: 1fr;
  }

  .toolbar {
    display: grid;
  }

  .entry-grid {
    grid-template-columns: 1fr;
  }

  .edit-form-grid,
  .edit-extra-grid {
    grid-template-columns: 1fr;
  }
}
</style>
