<template>
  <div class="competition-detail">
    <AdminPageHeader v-if="competition" :title="competition.name">
      <template #leading>
        <button class="breadcrumb-link" type="button" @click="router.push('/admin/competitions')">
          <Back />
          比赛管理
        </button>
      </template>
      <template #meta>
        <div class="meta-line">
          <span :class="['state-badge', statusInfo.tone]">{{ statusInfo.label }}</span>
          <span v-for="item in headerMetaItems" :key="item.key">{{ item.label }}</span>
        </div>
      </template>
      <template #actions>
        <div class="head-action-group">
          <span
            class="disabled-action-tip"
            :data-disabled-reason="stagePrimaryActionDisabledReason || null"
          >
            <button
              class="tool-button primary"
              type="button"
              :disabled="!stagePrimaryAction.enabled"
              @click="handlePrimaryAction"
            >
              {{ stagePrimaryAction.text }}
              <Right />
            </button>
          </span>
          <details class="more-actions">
            <summary>更多</summary>
            <div class="more-actions-menu">
              <button
                v-for="action in stageSecondaryActions"
                :key="action.key"
                :class="{ danger: action.danger }"
                type="button"
                @click="action.handler"
              >
                {{ action.label }}
              </button>
            </div>
          </details>
        </div>
      </template>
    </AdminPageHeader>

    <section v-if="competition" class="detail-shell">
      <div class="detail-tabbar">
        <nav class="detail-tabs" aria-label="比赛详情导航">
          <button
            v-for="tab in detailTabs"
            :key="tab.key"
            :class="{ active: activeTab === tab.key, disabled: !tab.enabled }"
            :aria-disabled="!tab.enabled"
            :title="tab.disabledReason || tab.label"
            type="button"
            @click="handleDetailTabChange(tab.key)"
          >
            <component :is="tab.icon" />
            {{ tab.label }}
          </button>
        </nav>
        <div v-if="tabSaveAction" class="tab-save-actions">
          <button class="tool-button primary" type="button" @click="tabSaveAction.handler">
            <Check />
            {{ tabSaveAction.label }}
          </button>
        </div>
      </div>

      <main class="tab-content">
        <section v-if="activeTab === 'overview'" class="tab-panel">
          <div class="overview-grid">
            <article class="metric-card">
              <small>开放报名准备</small>
              <strong>{{ registrationReadyCount }} / {{ registrationRequiredChecks.length }}</strong>
            </article>
            <article class="metric-card">
              <small>当前轮次</small>
              <strong>{{ currentRound?.name || '-' }}</strong>
            </article>
            <article class="metric-card">
              <small>当前轮次桌数</small>
              <strong>{{ currentRoundTables.length }} 桌</strong>
            </article>
            <article class="metric-card">
              <small>{{ isFeedbackOnlyCompetition ? '诊断发布' : (currentRoundIsTerminal ? '结果确认' : '晋级名单') }}</small>
              <strong>{{ isFeedbackOnlyCompetition ? (canPublishResults ? '可发布' : feedbackFinalizedCount) : (currentRoundIsTerminal ? (canPublishResults ? '可发布' : '待确认') : advancedPool.length) }}</strong>
            </article>
          </div>

          <article v-if="beerCoinApplicable" class="panel-card beer-coin-settlement-card">
            <div class="panel-heading">
              <h2>啤酒币结算</h2>
            </div>
            <div class="beer-coin-settlement-grid">
              <div>
                <small>当前可用余额</small>
                <strong>{{ beerCoinWalletBalanceText }}</strong>
              </div>
              <div>
                <small>{{ competition.status === 'DRAFT' ? '发布最低消耗' : '预计总消耗（每款 1 枚）' }}</small>
                <strong>{{ formatInteger(beerCoinSettlement.requiredQuantity) }} 枚</strong>
              </div>
              <div>
                <small>已扣除</small>
                <strong>{{ formatInteger(beerCoinSettlement.chargedQuantity) }} 枚</strong>
              </div>
              <div v-if="competition.status !== 'DRAFT'">
                <small>有效酒款</small>
                <strong>{{ formatInteger(beerCoinSettlement.effectiveEntryCount) }} 款</strong>
              </div>
            </div>
            <div v-if="beerCoinBalanceUnknown" class="beer-coin-settlement-footer">
              <span>啤酒币余额读取失败，暂时无法确认能否继续</span>
              <button class="link-action" type="button" :disabled="beerCoinWalletLoading" @click="loadBeerCoinOverview">
                {{ beerCoinWalletLoading ? '重新读取中' : '重新读取' }}
                <Refresh />
              </button>
            </div>
            <div v-else-if="beerCoinWalletInsufficient" class="beer-coin-settlement-footer">
              <span>{{ competition.status === 'DRAFT' ? '当前余额不足，无法发布报名' : '当前余额不足，无法进入评审准备' }}</span>
              <button class="link-action" type="button" @click="goToBeerCoins">
                购买啤酒币
                <Right />
              </button>
            </div>
          </article>

          <div class="two-column">
            <article class="panel-card">
              <div class="panel-heading">
                <h2>当前待办</h2>
                <span>{{ overviewActionItems.length }} 项</span>
              </div>
              <div class="alert-list">
                <p v-if="overviewActionItems.length === 0" class="success">
                  <CircleCheck />
                  <span>当前阶段没有阻塞项，可以继续推进</span>
                </p>
                <p v-for="item in overviewActionItems" v-else :key="item.key" :class="item.level">
                  <component :is="item.level === 'danger' ? Warning : Clock" />
                  <span>{{ item.text }}</span>
                  <button v-if="item.targetTab" class="link-action" type="button" @click="handleDetailTabChange(item.targetTab)">去处理</button>
                </p>
              </div>
            </article>

            <article class="panel-card">
              <div class="panel-heading">
                <h2>轮次信息</h2>
                <span>{{ rounds.length }} 个节点</span>
              </div>
              <div class="round-path">
                <span v-for="round in rounds" :key="round.id" :class="{ active: round.id === activeRoundId }">
                  <strong>{{ round.name }}</strong>
                  <small>{{ round.tables.length }} 桌 · {{ countRoundEntries(round) }} 款</small>
                </span>
              </div>
            </article>
          </div>

          <article class="panel-card">
            <div class="panel-heading">
              <h2>阶段任务</h2>
            </div>
            <div class="future-task-list">
              <button
                v-for="task in futureStageTasks"
                :key="task.key"
                :class="['future-task', task.state]"
                type="button"
                @click="handleFutureTask(task)"
              >
                <span>
                  <strong>{{ task.label }}</strong>
                  <small>{{ task.detail }}</small>
                </span>
                <em>{{ task.statusText }}</em>
              </button>
            </div>
          </article>
        </section>

        <section v-if="activeTab === 'analysis'" class="tab-panel analysis-panel">
          <CompetitionAnalyticsPanel
            :analytics="competitionAnalytics"
            :loading="competitionAnalyticsLoading"
          />
        </section>

        <section v-if="activeTab === 'baseInfo'" class="tab-panel base-info-panel">
          <div v-if="!editable.baseInfo" class="edit-banner locked">
            <Lock />
            {{ editable.description ? '当前阶段仅允许维护赛事简介，价格和报名时间已锁定' : '当前阶段基础信息已锁定' }}
          </div>

          <article class="panel-card base-info-card">
            <div class="panel-heading base-info-heading">
              <div>
                <h2>基础信息</h2>
              </div>
              <button
                class="tool-button primary"
                type="button"
                :disabled="!baseInfoDirty"
                @click="saveBaseInfo"
              >
                <Check />
                保存基础信息
              </button>
            </div>
            <div class="base-info-groups">
              <label class="wide-field">
                <span>比赛名称</span>
                <input v-model.trim="baseForm.name" :disabled="!editable.baseInfo" />
              </label>

              <section class="form-subgroup">
                <h3>赛事属性</h3>
                <div class="base-form-grid">
                  <label>
                    <span>比赛日期</span>
                    <input v-model="baseForm.competitionDate" type="date" :disabled="!editable.baseInfo" />
                  </label>
                  <label>
                    <span>比赛类型</span>
                    <select v-model="baseForm.brewType" :disabled="!editable.baseInfo">
                      <option v-for="option in brewTypeOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
                    </select>
                  </label>
                </div>
              </section>

              <section class="form-subgroup">
                <h3>报名时间</h3>
                <div class="base-form-grid">
                  <label>
                    <span>报名开始时间</span>
                    <input v-model="baseForm.registrationStart" type="datetime-local" :disabled="!editable.baseInfo" />
                  </label>
                  <label>
                    <span>报名截止时间</span>
                    <input v-model="baseForm.registrationDeadline" type="datetime-local" :disabled="!editable.baseInfo" />
                  </label>
                </div>
              </section>

              <section class="form-subgroup">
                <h3>费用规则</h3>
                <div class="base-form-grid">
                  <label>
                    <span>普通报名费</span>
                    <div class="fee-field">
                      <input v-model.number="baseForm.entryFee" min="0" step="0.01" type="number" :disabled="!editable.basePrice" />
                      <span>元 / 款</span>
                    </div>
                  </label>
                </div>
                <label class="tier-toggle" :class="{ enabled: baseForm.earlyBirdEnabled }">
                  <span>启用早鸟价</span>
                  <el-switch v-model="baseForm.earlyBirdEnabled" aria-label="启用早鸟价" :disabled="!editable.basePrice" />
                </label>
                <div v-if="baseForm.earlyBirdEnabled" class="base-form-grid">
                  <label>
                    <span>早鸟价</span>
                    <div class="fee-field">
                      <input v-model.number="baseForm.earlyBirdFee" min="0" step="0.01" type="number" :disabled="!editable.basePrice" />
                      <span>元 / 款</span>
                    </div>
                  </label>
                  <label>
                    <span>早鸟截止时间</span>
                    <input v-model="baseForm.earlyBirdDeadline" type="datetime-local" :disabled="!editable.basePrice" />
                  </label>
                </div>
                <CompetitionPromotionFields :form="baseForm" :disabled="!editable.basePrice" />
                <div v-if="baseForm.tierPricingEnabled" :class="['tier-editor', { 'with-earlybird': baseForm.earlyBirdEnabled }]">
                  <div class="tier-editor-head">
                    <span aria-hidden="true">起始款数</span>
                    <span aria-hidden="true">折后单价</span>
                    <span aria-hidden="true">折算</span>
                    <span v-if="baseForm.earlyBirdEnabled" aria-hidden="true">早鸟期单价</span>
                    <button v-if="editable.basePrice" type="button" class="text-button tier-add-button" @click="addBaseFeeTier">添加阶梯</button>
                  </div>
                  <div v-for="(tier, index) in baseForm.feeTiers" :key="tier.id || index" class="tier-editor-row">
                    <div class="fee-field">
                      <input v-model.number="tier.startQuantity" :aria-label="`第 ${index + 1} 档起始款数`" min="2" step="1" type="number" :disabled="!editable.basePrice" />
                      <span>款起</span>
                    </div>
                    <div class="tier-rate-cell">
                      <div class="fee-field" :class="{ invalid: editable.basePrice && Boolean(feeTierDisplayIssue(tier, index, baseForm.feeTiers, baseForm.entryFee)) }">
                        <input v-model.number="tier.price" :aria-label="`第 ${index + 1} 档折后单价`" :aria-invalid="editable.basePrice && Boolean(feeTierDisplayIssue(tier, index, baseForm.feeTiers, baseForm.entryFee))" min="0" step="0.01" type="number" :disabled="!editable.basePrice" />
                        <span>元 / 款</span>
                      </div>
                      <p v-if="editable.basePrice && feeTierDisplayIssue(tier, index, baseForm.feeTiers, baseForm.entryFee)" class="tier-field-error">{{ feeTierDisplayIssue(tier, index, baseForm.feeTiers, baseForm.entryFee) }}</p>
                    </div>
                    <span class="tier-example-price">{{ tierPriceToZhe(tier.price, baseForm.entryFee) || '—' }}</span>
                    <span v-if="baseForm.earlyBirdEnabled" class="tier-example-price">{{ earlyBirdTierPrice(tier.price, baseForm.entryFee, baseForm.earlyBirdFee) || '—' }}<small>元 / 款</small></span>
                    <button v-if="editable.basePrice" class="icon-button tier-remove-button" title="删除阶梯" :aria-label="`删除第 ${index + 1} 档阶梯`" type="button" @click="baseForm.feeTiers.splice(index, 1)"><Delete /></button>
                  </div>
                  <p v-if="baseForm.earlyBirdEnabled" class="tier-pricing-hint">早鸟期内按早鸟价折算同一比例</p>
                </div>
              </section>

              <section v-if="isTenantCompetition" class="form-subgroup collection-config-group">
                <div class="collection-config-head">
                  <h3>报名收款</h3>
                  <button
                    class="tool-button primary"
                    type="button"
                    :disabled="!collectionEditable || !collectionDirty || collectionSaving"
                    @click="saveCollectionConfig"
                  >
                    <Check />
                    {{ collectionSaving ? '保存中' : '保存收款配置' }}
                  </button>
                </div>
                <div v-if="!collectionEditable" class="edit-banner locked">
                  <Lock />
                  进入评审准备后收款配置已锁定，厂商付款页仍按既有配置展示
                </div>
                <div class="collection-method-switch" role="radiogroup" aria-label="支持的收款方式">
                  <button
                    v-for="option in collectionMethodOptions"
                    :key="option.value"
                    type="button"
                    role="radio"
                    :aria-checked="collectionForm.methodMode === option.value"
                    :class="{ active: collectionForm.methodMode === option.value }"
                    :disabled="!collectionEditable"
                    @click="collectionForm.methodMode = option.value"
                  >
                    {{ option.label }}
                  </button>
                </div>
                <div v-if="collectionWechatEnabled" class="collection-qr-card">
                  <button
                    v-if="collectionQrPreviewUrl"
                    class="collection-qr-thumb"
                    type="button"
                    title="点击放大查看"
                    aria-label="放大查看收款码"
                    @click="collectionQrPreviewOpen = true"
                  >
                    <img :src="collectionQrPreviewUrl" alt="收款码" />
                  </button>
                  <div v-else class="collection-qr-thumb empty" aria-hidden="true">
                    <Plus />
                  </div>
                  <div class="collection-qr-meta">
                    <strong>{{ collectionQrStatusText }}</strong>
                    <small v-if="collectionForm.qrFile">{{ collectionSaving ? '正在保存新收款码…' : '保存后生效' }}</small>
                  </div>
                  <div v-if="collectionEditable" class="collection-qr-actions">
                    <button
                      v-if="collectionQrPreviewUrl"
                      class="tool-button primary"
                      type="button"
                      @click="adjustCollectionQr"
                    >
                      <EditPen />
                      调整位置
                    </button>
                    <button class="tool-button" type="button" @click="collectionQrInput?.click()">
                      <Plus />
                      {{ collectionQrAssetId ? '更换收款码' : '上传收款码' }}
                    </button>
                  </div>
                </div>
                <input
                  ref="collectionQrInput"
                  class="hidden-file-input"
                  type="file"
                  accept="image/jpeg,image/png,image/webp"
                  @change="selectCollectionQr"
                />
                <div v-if="collectionBankEnabled" class="base-form-grid">
                  <label>
                    <span>收款户名</span>
                    <input v-model.trim="collectionForm.bankAccountName" :disabled="!collectionEditable" placeholder="请输入银行开户名称" />
                  </label>
                  <label>
                    <span>银行账号</span>
                    <input v-model.trim="collectionForm.bankAccountNo" :disabled="!collectionEditable" placeholder="请输入收款银行账号" />
                  </label>
                  <label class="wide-field">
                    <span>开户银行</span>
                    <input v-model.trim="collectionForm.bankName" :disabled="!collectionEditable" placeholder="请输入开户银行及支行" />
                  </label>
                </div>
                <div class="base-form-grid">
                  <label class="wide-field">
                    <span>付款备注要求</span>
                    <input v-model.trim="collectionForm.collectionNote" :disabled="!collectionEditable" maxlength="255" placeholder="例如：付款时请备注厂牌名称" />
                  </label>
                  <label class="wide-field">
                    <span>付款咨询联系 <b>*</b></span>
                    <input v-model.trim="collectionForm.paymentContact" :disabled="!collectionEditable" maxlength="128" placeholder="微信号或手机号，付款的厂商遇到问题时联系" />
                  </label>
                </div>
                <label class="tier-toggle" :class="{ enabled: collectionForm.skipPaymentConfirm }">
                  <span>跳过付款确认</span>
                  <el-switch
                    v-model="collectionForm.skipPaymentConfirm"
                    aria-label="跳过付款确认"
                    :disabled="!collectionEditable || !collectionWechatEnabled"
                  />
                </label>
                <label class="tier-toggle" :class="{ enabled: collectionForm.paymentRemarkRequired }">
                  <span>付款备注必填</span>
                  <el-switch
                    v-model="collectionForm.paymentRemarkRequired"
                    aria-label="付款备注必填"
                    :disabled="!collectionEditable"
                  />
                </label>
              </section>

              <section v-if="!isTenantCompetition" class="form-subgroup refund-policy-group">
                <div class="refund-policy-heading">
                  <h3>退款审批</h3>
                  <el-tooltip :content="refundPolicyTooltip" placement="top">
                    <button class="hint-marker" type="button" aria-label="查看退款审批说明">?</button>
                  </el-tooltip>
                </div>
                <div class="refund-policy-editor">
                  <div class="refund-mode-switch" role="radiogroup" aria-label="退款审批方式">
                    <button
                      :class="{ active: baseForm.refundApprovalMode === 'AUTO_APPROVE' }"
                      type="button"
                      :disabled="!competition.refundPolicyEditable || refundPolicySaving"
                      @click="baseForm.refundApprovalMode = 'AUTO_APPROVE'"
                    >
                      自动同意
                    </button>
                    <button
                      :class="{ active: baseForm.refundApprovalMode === 'MANUAL_REVIEW' }"
                      type="button"
                      :disabled="!competition.refundPolicyEditable || refundPolicySaving"
                      @click="baseForm.refundApprovalMode = 'MANUAL_REVIEW'"
                    >
                      管理员审批
                    </button>
                  </div>
                  <button
                    class="tool-button"
                    type="button"
                    :disabled="!competition.refundPolicyEditable || !refundPolicyDirty || refundPolicySaving"
                    @click="saveRefundPolicy"
                  >
                    {{ refundPolicySaving ? '保存中' : '保存退款设置' }}
                  </button>
                </div>
              </section>

              <section class="form-subgroup">
                <h3>赛事展示</h3>
                <label class="wide-field">
                  <span>赛事简介</span>
                  <textarea v-model.trim="baseForm.description" maxlength="1000" rows="4" :disabled="!editable.description" />
                </label>
                <label class="wide-field">
                  <span>参赛细则链接</span>
                  <input v-model.trim="baseForm.rulesUrl" placeholder="例如 https://mp.weixin.qq.com/s/..." :disabled="!editable.description" />
                </label>
              </section>
            </div>
          </article>

          <article class="panel-card base-info-card">
            <div class="panel-heading">
              <div>
                <h2>送样信息</h2>
              </div>
            </div>
            <div class="base-form-grid">
              <label>
                <span>送样方式</span>
                <select v-model="baseForm.deliveryMethod" :disabled="!editable.baseInfo">
                  <option value="BOTH">快递寄送 / 现场送样</option>
                  <option value="EXPRESS">仅快递寄送</option>
                  <option value="ONSITE">仅现场送样</option>
                </select>
              </label>
              <label>
                <span>地址展示</span>
                <select v-model="baseForm.logisticsVisibility" :disabled="!editable.baseInfo">
                  <option value="PAYMENT_CONFIRMED">支付成功后显示完整地址</option>
                  <option value="LOGIN_REQUIRED">登录后显示完整地址</option>
                  <option value="PUBLIC">公开显示完整地址</option>
                </select>
              </label>
              <label>
                <span>送达开始</span>
                <input v-model="baseForm.sampleArrivalStart" type="datetime-local" :disabled="!editable.baseInfo" />
              </label>
              <label>
                <span>送达截止</span>
                <input v-model="baseForm.sampleArrivalDeadline" type="datetime-local" :disabled="!editable.baseInfo" />
              </label>
              <label>
                <span>收件人</span>
                <input v-model.trim="baseForm.deliveryRecipient" :disabled="!editable.baseInfo" />
              </label>
              <label>
                <span>收件联系电话</span>
                <input v-model.trim="baseForm.deliveryPhone" :disabled="!editable.baseInfo" />
              </label>
              <label class="wide-field">
                <span>收件地址</span>
                <input v-model.trim="baseForm.deliveryAddress" :disabled="!editable.baseInfo" />
              </label>
              <label>
                <span>样品数量要求</span>
                <input v-model.trim="baseForm.sampleQuantityNote" :disabled="!editable.baseInfo" />
              </label>
              <label class="wide-field">
                <span>粘贴标签说明</span>
                <textarea v-model.trim="baseForm.deliveryNote" rows="3" :disabled="!editable.baseInfo" />
              </label>
            </div>
          </article>
        </section>

        <section v-if="activeTab === 'sponsors'" class="tab-panel sponsor-panel">
          <article class="panel-card sponsor-config-card">
            <div class="panel-heading">
              <div>
                <h2>投屏赞助商</h2>
              </div>
              <button class="tool-button" type="button" @click="addSponsor">
                <Plus />
                添加赞助商
              </button>
            </div>

            <div v-if="sponsorForm.length" class="sponsor-editor-list">
              <article v-for="(sponsor, index) in sponsorForm" :key="sponsor.localId" class="sponsor-editor-row">
                <div class="sponsor-logo-box">
                  <img v-if="sponsor.logoUrl" :src="sponsor.logoUrl" :alt="sponsor.sponsorName || '赞助商 Logo'" />
                  <span v-else>{{ sponsor.sponsorName?.slice(0, 2) || 'Logo' }}</span>
                </div>
                <div class="sponsor-fields">
                  <label>
                    <span>赞助等级</span>
                    <input v-model.trim="sponsor.tierLabel" placeholder="例如 主办方、首席赞助、行业赞助" />
                  </label>
                  <label>
                    <span>品牌名称</span>
                    <input v-model.trim="sponsor.sponsorName" placeholder="公开展示名称" />
                  </label>
                  <label>
                    <span>排序</span>
                    <input v-model.number="sponsor.sortOrder" min="0" type="number" />
                  </label>
                </div>
                <div class="sponsor-controls">
                  <label class="inline-check">
                    <input v-model="sponsor.featured" type="checkbox" />
                    重点展示
                  </label>
                  <label class="inline-check">
                    <input v-model="sponsor.enabled" type="checkbox" />
                    启用
                  </label>
                  <input
                    :ref="(el) => setSponsorLogoInputRef(el, sponsor.localId)"
                    accept="image/jpeg,image/png,image/webp"
                    class="hidden-file-input"
                    type="file"
                    @change="handleSponsorLogoChange($event, sponsor)"
                  />
                  <button class="tool-button" type="button" :disabled="sponsor.uploading" @click="triggerSponsorLogoInput(sponsor.localId)">
                    {{ sponsor.uploading ? '上传中' : '上传 Logo' }}
                  </button>
                  <button class="icon-button danger" type="button" @click="removeSponsor(index)">
                    <Delete />
                  </button>
                </div>
              </article>
            </div>
            <div v-else class="empty-state sponsor-empty">
              <strong>还没有赞助商配置</strong>
            </div>
          </article>

          <div v-if="sponsorLogoCrop.open" class="sponsor-logo-crop-mask" @click.self="cancelSponsorLogoCrop">
            <section class="sponsor-logo-crop-dialog" role="dialog" aria-modal="true" aria-label="调整 Logo">
              <header>
                <div>
                  <h3>调整 Logo</h3>
                  <span>拖动图片调整位置，缩放后确认上传</span>
                </div>
                <button class="icon-button" type="button" @click="cancelSponsorLogoCrop">
                  <Close />
                </button>
              </header>

              <div
                class="sponsor-logo-crop-stage"
                @pointerdown="startSponsorLogoDrag"
                @pointermove="moveSponsorLogoDrag"
                @pointerup="endSponsorLogoDrag"
                @pointercancel="endSponsorLogoDrag"
                @pointerleave="endSponsorLogoDrag"
                @wheel.prevent="zoomSponsorLogoCrop"
              >
                <img
                  v-if="sponsorLogoCrop.previewUrl"
                  :src="sponsorLogoCrop.previewUrl"
                  alt="Logo 预览"
                  draggable="false"
                  :style="sponsorLogoCropImageStyle"
                  @load="handleSponsorLogoPreviewLoad"
                />
                <div class="sponsor-logo-crop-frame" aria-hidden="true" />
              </div>

              <div class="sponsor-logo-crop-tools">
                <label>
                  <span>缩放</span>
                  <input v-model.number="sponsorLogoCrop.scale" min="1" max="3" step="0.01" type="range" />
                </label>
                <button class="tool-button" type="button" @click="resetSponsorLogoCrop">重置</button>
                <button class="tool-button primary" type="button" :disabled="sponsorLogoCrop.uploading" @click="confirmSponsorLogoCrop">
                  {{ sponsorLogoCrop.uploading ? '上传中' : '确认上传' }}
                </button>
              </div>
            </section>
          </div>
        </section>

        <section v-if="activeTab === 'entryConfig'" class="tab-panel entry-config-panel">
          <div v-if="!editable.categories && !editable.styleLibrary && !editable.entryFields" class="edit-banner locked">
            <Lock />
            比赛已进入后续流程，报名结构已锁定，投递组别和补充字段不再直接编辑
          </div>

          <article class="panel-card category-card">
            <div class="panel-heading">
              <div>
                <h2>投递组别</h2>
              </div>
              <div class="panel-actions">
                <button class="tool-button" type="button" :disabled="!categoryForm.length" @click="handleExportCategoryStyles">
                  <Download />
                  导出组别与风格
                </button>
                <template v-if="editable.categories">
                  <button class="tool-button" type="button" @click="syncCategoryFormFromStyleLibrary">
                    <CircleCheck />
                    按分类生成
                  </button>
                  <button class="tool-button" type="button" @click="addCategoryItem">
                    <Plus />
                    添加组别
                  </button>
                </template>
              </div>
            </div>
            <div v-if="categoryForm.length" class="category-scope-list">
              <div
                v-for="(item, index) in categoryForm"
                :key="item.localId"
                :class="['category-scope-row', { expanded: item.expanded }]"
              >
                <div class="category-scope-head">
                  <input
                    v-if="editable.categories"
                    v-model.trim="item.name"
                    placeholder="例如 IPA"
                    :aria-label="`投递组别 ${index + 1}`"
                  />
                  <strong v-else class="category-scope-name">{{ item.name || '未命名组别' }}</strong>
                  <button
                    class="scope-summary-button"
                    type="button"
                    :disabled="!editable.styleLibrary"
                    :aria-expanded="item.expanded"
                    @click="toggleCategoryScope(item)"
                  >
                    <span :class="{ warning: !isCategoryRestricted(item) }">{{ categoryScopeSummary(item) }}</span>
                    <Right class="scope-chevron" />
                  </button>
                  <button
                    v-if="editable.categories"
                    class="icon-button"
                    type="button"
                    title="删除投递组别"
                    @click="removeCategoryItem(index)"
                  >
                    <Delete />
                  </button>
                </div>

                <p v-if="!item.expanded && categoryScopeNames(item)" class="category-scope-meta">{{ categoryScopeNames(item) }}</p>

                <div v-if="item.expanded" class="category-scope-picker">
                  <div class="scope-toolbar">
                    <label class="scope-restrict-switch">
                      <span>限定可选风格</span>
                      <el-switch
                        :model-value="isCategoryRestricted(item)"
                        :disabled="!editable.styleLibrary"
                        aria-label="限定该组别的可选风格"
                        @change="toggleCategoryRestriction(item, $event)"
                      />
                    </label>
                    <input
                      v-if="isCategoryRestricted(item)"
                      v-model.trim="item.search"
                      class="scope-search"
                      type="search"
                      placeholder="搜索分类、风格名或编号"
                      @input="handleScopeSearch(item)"
                    />
                    <span v-if="isCategoryRestricted(item)" class="scope-count">已选 {{ selectedStyleCount(item) }} 个风格</span>
                    <button
                      v-if="isCategoryRestricted(item)"
                      class="text-action"
                      type="button"
                      @click="setCategoryScopeAll(item)"
                    >
                      改为不限风格
                    </button>
                    <button
                      v-if="isCategoryRestricted(item)"
                      class="text-action"
                      type="button"
                      @click="clearCategoryScope(item)"
                    >
                      清空已选
                    </button>
                  </div>

                  <div v-if="unmatchedStyleNames(item).length" class="scope-unmatched">
                    <span>{{ unmatchedStyleNames(item).length }} 个已选风格不在当前风格库</span>
                    <button class="text-action" type="button" @click="removeUnmatchedStyles(item)">移除</button>
                  </div>

                  <div v-if="!isCategoryRestricted(item)" class="scope-unrestricted">
                    <span>不限风格：厂商选择该组别后，可从全部 {{ allStyleNames.length }} 个风格中任选一项</span>
                    <button class="text-action" type="button" @click="toggleCategoryRestriction(item, true)">限定可选风格</button>
                  </div>

                  <template v-else>
                  <p class="scope-restrict-hint">厂商选择该组别后，只能从下方勾选的风格中选择</p>
                  <div class="scope-picker-grid">
                    <div class="scope-category-rail">
                      <div
                        v-if="item.search"
                        :class="['scope-category-item', 'scope-category-result', { active: item.activeCategory === SCOPE_SEARCH_KEY }]"
                        @click="item.activeCategory = SCOPE_SEARCH_KEY"
                      >
                        <span class="scope-category-name">搜索结果</span>
                        <small>{{ searchResultStyles(item).length }}</small>
                      </div>
                      <div
                        v-for="group in visibleScopeCategories(item)"
                        :key="group.name"
                        :class="['scope-category-item', { active: item.activeCategory === group.name }]"
                        @click="item.activeCategory = group.name"
                      >
                        <span
                          class="scope-category-code"
                          :title="scopeCategoryCode(group)"
                        >{{ scopeCategoryCode(group) }}</span>
                        <el-checkbox
                          :model-value="categoryStyleState(item, group).checked"
                          :indeterminate="categoryStyleState(item, group).indeterminate"
                          @click.stop
                          @change="toggleCategoryStyles(item, group, $event)"
                        />
                        <span class="scope-category-name" :title="group.name">{{ group.name }}</span>
                        <small>{{ categoryStyleState(item, group).count }}/{{ group.styles.length }}</small>
                      </div>
                      <p v-if="!visibleScopeCategories(item).length" class="empty-line">没有匹配的分类</p>
                    </div>

                    <div class="scope-style-pane">
                      <div class="scope-style-head">
                        <strong>{{ scopePaneTitle(item) }}</strong>
                        <span>{{ categoryScopeStyles(item).length }} 个</span>
                        <button
                          class="text-action"
                          type="button"
                          :disabled="!categoryScopeStyles(item).length"
                          @click="toggleAllVisibleStyles(item)"
                        >
                          {{ allVisibleStylesSelected(item) ? '取消全选' : '全选' }}
                        </button>
                      </div>
                      <label
                        v-for="style in categoryScopeStyles(item)"
                        :key="style.id || style.name"
                        class="scope-style-row"
                      >
                        <el-checkbox
                          :model-value="isStyleSelected(item, style.name)"
                          @change="toggleStyleSelection(item, style, $event)"
                        />
                        <span v-if="style.styleCode" class="scope-style-code">{{ style.styleCode }}</span>
                        <span class="scope-style-name" :title="style.name">{{ style.name }}</span>
                        <small v-if="item.search && style.categoryName" class="scope-style-category">{{ style.categoryName }}</small>
                      </label>
                      <p v-if="!categoryScopeStyles(item).length" class="empty-line">
                        {{ item.search ? '没有匹配的风格' : '请选择左侧分类' }}
                      </p>
                    </div>
                  </div>
                  </template>
                </div>
              </div>
            </div>
            <p v-else class="empty-line">当前没有投递组别数据，请管理员修正</p>
          </article>

          <article class="panel-card library-card">
            <div class="panel-heading library-heading">
              <div>
                <h2>报名风格</h2>
              </div>
            </div>
            <div class="library-config-block">
              <div class="library-control-row">
                <select v-model="selectedStyleLibraryVersion" :disabled="!editable.styleLibrary" aria-label="当前风格库">
                  <option v-for="library in styleLibraryOptions" :key="library.value" :value="library.value">
                    {{ library.label }}
                  </option>
                </select>
                <button class="tool-button" type="button" @click="openSelectedStyleLibrary">
                  查看风格库
                </button>
                <button v-if="editable.styleLibrary" class="tool-button primary" type="button" @click="saveStyleLibrary">
                  保存风格库
                </button>
              </div>
            </div>
            <div class="style-distribution">
              <div class="style-distribution-head">
                <strong>分类分布</strong>
              </div>
              <div
                ref="styleDistributionListRef"
                :class="['style-distribution-list', { 'has-more': styleDistributionHasOverflow }]"
              >
                <span v-for="category in styleCategorySummary" :key="category.name">
                  <b>{{ category.name }}</b>
                  <small>{{ category.count }} 个风格</small>
                </span>
                <button
                  v-if="styleDistributionHasOverflow"
                  class="style-distribution-more"
                  type="button"
                  @click="openSelectedStyleLibrary"
                >
                  ...更多
                </button>
                <p v-if="styleCategorySummary.length === 0" class="empty-line">当前风格库还没有可用分类</p>
              </div>
            </div>
          </article>

          <article class="panel-card field-config-card">
            <div class="panel-heading">
              <div>
                <h2>报名补充信息</h2>
              </div>
              <div v-if="editable.entryFields" class="panel-actions">
                <button class="tool-button" type="button" @click="addEntryField">
                  <Plus />
                  添加字段
                </button>
                <button class="tool-button primary" type="button" @click="saveEntryFields">
                  保存补充信息
                </button>
              </div>
            </div>
            <div class="data-table field-table">
              <div class="table-head">
                <span>字段名称</span>
                <span>类型</span>
                <span>提示文案</span>
                <span>必填</span>
                <span>评审可见</span>
                <span></span>
              </div>
              <div v-for="(field, index) in entryFieldForm" :key="field.localId" class="table-row">
                <input v-model.trim="field.fieldLabel" :disabled="!editable.entryFields" />
                <select v-model="field.fieldType" :disabled="!editable.entryFields">
                  <option value="text">短文本</option>
                  <option value="textarea">长文本</option>
                  <option value="number">数字</option>
                  <option value="select">选项</option>
                  <option value="multi_select">多选</option>
                </select>
                <input v-model.trim="field.helpText" :disabled="!editable.entryFields" placeholder="给厂牌看的填写说明" />
                <label class="check-control"><input v-model="field.required" type="checkbox" :disabled="!editable.entryFields" /> 必填</label>
                <label class="check-control"><input v-model="field.visibleToJudges" type="checkbox" :disabled="!editable.entryFields" /> 评审可见</label>
                <button class="icon-button" type="button" :disabled="!editable.entryFields" @click="removeItem(entryFieldForm, index)">
                  <Delete />
                </button>
                <div v-if="['select', 'multi_select'].includes(field.fieldType)" class="field-option-panel">
                  <div class="option-editor-head"><span>候选项（至少 2 个）</span><button type="button" @click="addFieldOption(field)">添加选项</button></div>
                  <div v-for="(_, optionIndex) in (field.options || [])" :key="`${field.localId}-option-${optionIndex}`" class="option-editor-row">
                    <input v-model.trim="field.options[optionIndex]" :disabled="!editable.entryFields" :placeholder="`选项 ${optionIndex + 1}`" />
                    <button type="button" :disabled="!editable.entryFields || optionIndex === 0" @click="moveFieldOption(field, optionIndex, -1)">上移</button>
                    <button type="button" :disabled="!editable.entryFields || optionIndex === field.options.length - 1" @click="moveFieldOption(field, optionIndex, 1)">下移</button>
                    <button class="danger-text" type="button" :disabled="!editable.entryFields" @click="removeItem(field.options, optionIndex)">删除</button>
                  </div>
                </div>
              </div>
              <p v-if="entryFieldForm.length === 0" class="empty-line">当前没有报名补充字段</p>
            </div>
          </article>
        </section>

        <section v-if="activeTab === 'entries'" class="tab-panel">
          <div class="entry-filter-panel" role="search" aria-label="参赛酒款筛选">
            <label class="entry-filter-field entry-filter-keyword">
              <span>编号/酒款</span>
              <div class="entry-filter-input">
                <Search />
                <input
                  v-model.trim="entryFilters.keyword"
                  placeholder="输入编号、酒款或厂牌"
                  @keyup.enter="applyEntryFilters"
                />
              </div>
            </label>
            <label class="entry-filter-field">
              <span>入库状态</span>
              <select v-model="entryFilters.deliveryStatus" @change="applyEntryFilters">
                <option value="">全部状态</option>
                <option value="NOT_SUBMITTED">待送样</option>
                <option value="SUBMITTED">已送样</option>
                <option value="RECEIVED">已入库</option>
              </select>
            </label>
            <label class="entry-filter-field">
              <span>支付状态</span>
              <select v-model="entryFilters.paymentStatus" @change="applyEntryFilters">
                <option value="">全部状态</option>
                <option value="UNPAID">待支付</option>
                <option value="PENDING_CONFIRM">待确认</option>
                <option value="EXPIRED">支付已过期</option>
                <option value="PAID">已支付</option>
                <option value="REFUNDED">已退款</option>
              </select>
            </label>
            <label v-if="entryCategoryOptions.length" class="entry-filter-field">
              <span>参赛组别</span>
              <select v-model="entryFilters.categoryId" @change="applyEntryFilters">
                <option value="">全部组别</option>
                <option v-for="category in entryCategoryOptions" :key="category.id" :value="String(category.id)">
                  {{ category.name }}
                </option>
              </select>
            </label>
            <div class="entry-filter-actions">
              <button class="entry-filter-submit" type="button" @click="applyEntryFilters">
                <Search />
                筛选
              </button>
              <button class="entry-filter-reset" type="button" :disabled="!hasEntryFilters" @click="resetEntryFilters">
                重置
              </button>
            </div>
          </div>
          <article class="panel-card">
            <div class="panel-heading">
              <div>
                <h2>参赛酒款</h2>
              </div>
              <span class="entry-result-count">共 {{ entryPageTotal }} 款</span>
              <button v-if="competition?.entriesSummary?.canceled" class="entry-canceled-link" type="button" @click="openCanceledEntries">
                已取消 {{ competition.entriesSummary.canceled }} 款
              </button>
              <button class="tool-button" type="button" @click="openAdminEntries">
                打开酒款管理
                <Right />
              </button>
            </div>
            <div class="data-table entries-table">
              <div class="table-head">
                <span>参赛酒款</span>
                <span>编号</span>
                <span>风格</span>
                <span>运单号</span>
                <span>进度</span>
                <span>操作</span>
              </div>
              <div
                v-for="entry in paginatedRoundEntryPool"
                :key="entry.uuid"
                :class="['table-row', { refunded: isRefundedEntry(entry), 'refund-priority': hasRefundPriority(entry) }]"
              >
                <div class="entry-main">
                  <strong>{{ entry.name || '-' }}</strong>
                  <small>{{ entry.breweryCompanyName || '未关联厂牌' }}</small>
                </div>
                <div class="entry-code-cell">
                  <strong>{{ entry.shortCode }}</strong>
                  <small v-if="entry.boxNumber" class="entry-box-number">箱 {{ entry.boxNumber }}</small>
                </div>
                <div class="entry-style-cell">
                  <strong>{{ entry.categoryName }}</strong>
                  <small>{{ entry.style }}</small>
                </div>
                <div class="entry-tracking-cell">
                  <strong>{{ entry.trackingNo || '-' }}</strong>
                  <small>{{ entry.carrier || '未填写快递公司' }}</small>
                </div>
                <div class="entry-followup">
                  <span :class="['entry-state-pill', entryLatestProgress(entry).tone]">{{ entryLatestProgress(entry).label }}</span>
                </div>
                <div class="entry-actions">
                  <button class="mini-action" type="button" @click="openAdminEntry(entry)">查看</button>
                  <button v-if="!isRefundedEntry(entry)" class="mini-action" type="button" :disabled="!canMarkEntryStored(entry)" @click="markEntryStoredAction(entry)">确认入库</button>
                </div>
              </div>
              <footer class="competition-pagination">
                <span>共 {{ entryPageTotal }} 款</span>
                <div class="pager-buttons">
                  <button type="button" :disabled="entryPagination.page <= 1" @click="changeEntryPage(entryPagination.page - 1)">上一页</button>
                  <button
                    v-for="page in entryVisiblePages"
                    :key="page"
                    :class="{ active: entryPagination.page === page }"
                    type="button"
                    @click="changeEntryPage(page)"
                  >
                    {{ page }}
                  </button>
                  <button type="button" :disabled="entryPagination.page >= entryTotalPages" @click="changeEntryPage(entryPagination.page + 1)">下一页</button>
                </div>
                <label>
                  <span>每页</span>
                  <select v-model.number="entryPagination.pageSize" @change="changeEntryPageSize">
                    <option :value="20">20</option>
                    <option :value="50">50</option>
                    <option :value="100">100</option>
                  </select>
                </label>
              </footer>
            </div>
          </article>
        </section>

        <section v-if="activeTab === 'judges'" class="tab-panel judges-panel">
          <div v-if="preplanningNotice" class="edit-banner preplanning-banner">
            <span>{{ preplanningNotice }}</span>
          </div>
          <TableAllocationWorkbench
            :allocation-mode="allocationMode"
            :saving="allocationDraftSaving"
            :rounds="rounds"
            :active-round-id="activeRoundId"
            :current-round="currentRound"
            :current-round-tables="currentRoundTables"
            :selected-round-table="selectedRoundTable"
            :selected-round-table-id="selectedRoundTableId"
            :editable-judges="canEditBaseJudgeTables"
            :judge-table-form="judgeTableForm"
            :role-options="roleOptions"
            :role-filters="roleFilters"
            :judge-keyword="judgeKeyword"
            :judge-role-filter="judgeRoleFilter"
            :selected-table-local-id="selectedTableLocalId"
            :selected-role="selectedRole"
            :judge-metrics="judgeMetrics"
            :judge-filter-counts="judgeFilterCounts"
            :validation-issues="validationIssues"
            :filtered-judge-pool="filteredJudgePool"
            :assignments-for-table="assignmentsForTable"
            :table-validation-issues="tableValidationIssues"
            :filtered-round-pool="filteredRoundPool"
            :current-pool-entries="currentPoolEntries"
            :round-category-filters="roundCategoryFilters"
            :round-category-filter="roundCategoryFilter"
            :round-keyword="roundKeyword"
            :selected-entry-uuids="selectedEntryUuids"
            :round-validation-issues="roundValidationIssues"
            :publish-disabled-reason="roundPublishDisabledReason"
            :can-publish="canPublishCurrentRound"
            :competition-type="competition?.competitionType || 'AWARD'"
            :get-judge="getJudge"
            :get-judge-initial="getJudgeInitial"
            :get-judge-assignment-summary="getJudgeAssignmentSummary"
            :is-assigned="isAssigned"
            :is-judge-active="isJudgeActive"
            :get-round-entry-assignment="getRoundEntryAssignment"
            :get-round-table-issues="getRoundTableIssues"
            :get-score-table-groups="getScoreTableGroups"
            :get-round-table-advisories="getRoundTableAdvisories"
            :get-base-table-advisories="getBaseTableAdvisories"
            :disabled-judge-pool="disabledJudgePool"
            :dragging-judge-public-id="draggingJudgePublicId"
            @update:allocation-mode="handleAllocationModeChange"
            @select-round="selectRound"
            @update:judge-keyword="judgeKeyword = $event"
            @update:judge-role-filter="judgeRoleFilter = $event"
            @update:round-keyword="roundKeyword = $event"
            @update:round-category-filter="roundCategoryFilter = $event"
            @select-assignment-target="selectAssignmentTarget"
            @add-judge-to-target="addJudgeToTarget"
            @add-judge-table="addJudgeTable"
            @remove-judge-table="removeJudgeTable"
            @update-judge-table-name="updateBaseJudgeTableName"
            @remove-assignment="removeAssignment"
            @save-judge-draft="saveCurrentJudgeDraft"
            @start-judge-drag="startJudgeDrag"
            @start-assignment-drag="startAssignmentDrag"
            @drop-on-role="dropOnRole"
            @clear-drag="clearDrag"
            @toggle-entry-selection="toggleEntrySelection"
            @add-selected-to-table="addSelectedEntriesToTable"
            @add-entry-to-selected-table="addEntryToSelectedRoundTable"
            @start-entry-drag="startEntryDrag"
            @open-entry-auto-assign="openEntryAutoAssignDialog"
            @select-round-table="selectedRoundTableId = $event"
            @drop-entry-on-round-table="dropEntryOnRoundTable"
            @remove-entry-from-round-table="removeEntryFromRoundTable"
            @update-table-captain="updateRoundTableCaptain"
            @update-round-table-name="updateRoundTableName"
            @update-table-scope="updateRoundTableScope"
            @update-table-target="updateRoundTableTarget"
            @update-category-target="updateRoundTableCategoryTarget"
            @set-round-captain="setRoundCaptainForSelectedTable"
            @update-round-target-mode="updateRoundTargetMode"
            @add-round-table="addRoundTable"
            @remove-round-table="removeRoundTable"
            @add-round-participant="addRoundParticipantToSelectedTable"
            @remove-round-participant="removeRoundParticipant"
            @drop-round-judge="dropRoundJudge"
            @drop-on-round-member="dropOnRoundMember"
            @publish-current-round="publishCurrentRound"
          />
        </section>

        <section v-if="activeTab === 'rounds'" class="tab-panel rounds-panel">
          <div v-if="preplanningNotice" class="edit-banner preplanning-banner">
            <span>{{ preplanningNotice }}</span>
          </div>
          <section :class="['round-planning-shell', { 'feedback-only-rounds': isFeedbackOnlyCompetition }]">
            <aside v-if="!isFeedbackOnlyCompetition" class="round-pyramid-panel" aria-label="晋级路径">
              <header class="round-pyramid-head">
                <h2>晋级路径</h2>
              </header>

              <div class="round-pyramid">
                <article
                  v-for="node in roundPyramidNodes"
                  :key="node.key"
                  :class="['pyramid-node', node.state, { active: node.active, actionable: node.actionable }]"
                  :style="{ '--node-width': `${node.width}%` }"
                  :role="node.actionable ? 'button' : undefined"
                  :tabindex="node.actionable ? 0 : undefined"
                  :title="node.hint"
                  @click="handleRoundPyramidNode(node)"
                  @keydown.enter.prevent="handleRoundPyramidNode(node)"
                  @keydown.space.prevent="handleRoundPyramidNode(node)"
                >
                  <span v-if="node.tableChips.length" class="pyramid-table-row">
                    <button
                      v-for="table in node.tableChips"
                      :key="`${node.key}-${table.id}`"
                      :class="{ active: table.active }"
                      type="button"
                      :title="table.label"
                      @click.stop="selectPyramidTable(node, table)"
                    >
                      {{ table.label }}
                      <span class="pyramid-table-popover">
                        <strong>{{ table.label }}</strong>
                        <small v-for="line in table.previewLines" :key="`${table.id}-${line}`">{{ line }}</small>
                      </span>
                    </button>
                    <i v-if="node.extraTableCount">+{{ node.extraTableCount }}</i>
                  </span>
                  <button
                    v-else-if="node.actionable"
                    class="pyramid-placeholder-mark"
                    type="button"
                    @click.stop="handleRoundPyramidNode(node)"
                  >
                    {{ node.placeholderText }}
                  </button>
                  <span v-else class="pyramid-placeholder-mark">{{ node.placeholderText }}</span>

                  <span class="pyramid-layer-caption">
                    <strong>{{ node.label }}</strong>
                    <em>{{ node.statusText }}</em>
                  </span>
                  <b v-if="node.summary">{{ node.summary }}</b>
                </article>
              </div>
            </aside>

            <section class="round-workspace">
              <article class="round-current-card">
                <div class="round-current-main">
                  <h2>{{ roundReadinessTitle }}</h2>
                  <p v-if="roundReadinessDetail">{{ roundReadinessDetail }}</p>
                </div>

                <div class="round-console-metrics">
                  <span v-for="metric in currentRoundMetrics" :key="metric.label">
                    {{ metric.label }}
                    <strong>{{ metric.value }}</strong>
                  </span>
                </div>

                <div class="round-primary-actions">
                  <label v-if="currentRound?.type === 'RANKING' && currentRound?.status === 'DRAFT'" class="round-target-control">
                    <span>轮次目标</span>
                    <select :value="currentRoundTargetMode" @change="updateRoundTargetMode($event.target.value)">
                      <option v-for="option in currentRoundTargetModeOptions" :key="option.value" :value="option.value">
                        {{ option.label }}
                      </option>
                    </select>
                  </label>
                  <button
                    v-if="currentRound?.status === 'DRAFT'"
                    :class="['tool-button', 'primary', { blocked: !canPublishCurrentRound }]"
                    type="button"
                    :aria-disabled="!canPublishCurrentRound"
                    @click="publishCurrentRound"
                  >
                    {{ currentRound?.type === 'SCORE' ? '发布给评审' : '发布给桌长和参与评审' }}
                  </button>
                  <button
                    v-if="currentRound?.roundNo === 1 && currentRound?.status === 'PUBLISHED'"
                    :class="['tool-button', { primary: firstRoundCompletionStatus.ready }]"
                    type="button"
                    :disabled="!firstRoundCompletionStatus.ready"
                    :title="firstRoundCompletionStatus.hint"
                    @click="completeFirstRoundAction"
                  >
                    确认首轮完成
                  </button>
                  <button v-if="currentRound?.status === 'SUBMITTED'" class="tool-button primary" type="button" @click="lockCurrentRound">
                    确认锁定
                  </button>
                  <button v-else-if="canLockCurrentDraftSourceRound" class="tool-button primary" type="button" @click="lockCurrentDraftSourceRound">
                    确认锁定上一轮
                  </button>
                  <button v-if="currentRoundIsTerminal && currentRound?.status === 'LOCKED'" class="tool-button primary" type="button" @click="goToResults">
                    去确认结果
                  </button>
                  <button v-if="currentRound?.type === 'RANKING' && currentRound?.status === 'DRAFT'" class="tool-button danger" type="button" @click="deleteCurrentDraftRound">
                    删除草稿轮
                  </button>
                  <button v-if="canCreateNextRound" class="tool-button primary" type="button" @click="openCreateRoundDialog">
                    {{ createNextRoundButtonText }}
                  </button>
                  <button class="tool-button" type="button" @click="openLiveDashboard">
                    打开投屏看板
                  </button>
                </div>
              </article>

              <section ref="roundProgressSection" class="round-table-overview">
                <header>
                  <div>
                    <h3>桌次进度</h3>
                  </div>
                  <span>{{ currentRoundTables.length }} 桌</span>
                </header>

                <div class="round-table-list">
                  <div
                    v-for="table in currentRoundTableSummaries"
                    :key="`round-summary-${table.id}`"
                    :class="['round-table-row', currentRound?.type === 'SCORE' ? 'score-row' : 'ranking-row', table.tone, { active: selectedRoundTableId === table.id }]"
                    @click="selectedRoundTableId = table.id"
                    @keydown.enter="selectedRoundTableId = table.id"
                    @keydown.space.prevent="selectedRoundTableId = table.id"
                    role="button"
                    tabindex="0"
                  >
                    <strong>{{ table.name }}</strong>
                    <span>{{ table.entryCount }} 款</span>
                    <span>桌长 {{ table.captainName }}</span>
                    <span>{{ table.primaryProgressLabel }} {{ table.primaryProgress }}</span>
                    <span v-if="currentRound?.type === 'RANKING'">{{ table.secondaryProgressLabel }} {{ table.secondaryProgress }}</span>
                    <span v-if="currentRound?.type === 'SCORE'">确认 {{ table.confirmationProgress }}</span>
                    <span>{{ table.targetLabel }} {{ table.targetDisplay }}</span>
                    <em>{{ table.statusText }}</em>
                    <button
                      class="round-table-detail-button"
                      type="button"
                      :title="currentRound?.type === 'RANKING' ? '查看排序详情' : '查看评分详情'"
                      @click.stop="openRoundTableScoreDetail(table.id)"
                    >
                      <Search />
                      详情
                    </button>
                  </div>
                  <p v-if="!currentRoundTables.length" class="empty-line">还没有轮次桌，先在分桌分配中安排首轮</p>
                </div>
              </section>

            </section>
          </section>
        </section>

        <section v-if="activeTab === 'score'" class="tab-panel score-config-panel">
          <div class="score-scope-list">
            <button
              v-for="scope in scoreScopes"
              :key="`score-scope-${scope.categoryId}`"
              :class="['score-scope-row', { active: selectedScoreScopeId === scope.categoryId }]"
              :aria-pressed="selectedScoreScopeId === scope.categoryId"
              type="button"
              @click="selectedScoreScopeId = scope.categoryId"
            >
              <span>{{ scope.label }}</span>
              <small v-if="scope.categoryId">特殊</small>
              <em :class="{ ready: scope.ready }">{{ scope.summary }}</em>
            </button>
            <div class="score-scope-add">
              <template v-if="editable.scoreConfigs && addableScoreCategories.length">
                <select
                  v-model="newScoreScopeCategoryId"
                  :class="{ placeholder: !newScoreScopeCategoryId }"
                >
                  <option :value="null" disabled>选择组别</option>
                  <option v-for="category in addableScoreCategories" :key="category.id" :value="category.id">
                    {{ category.name }}
                  </option>
                </select>
                <button
                  class="tool-button"
                  type="button"
                  :disabled="!newScoreScopeCategoryId"
                  @click="addScoreScope"
                >
                  <Plus />
                  添加评分表
                </button>
              </template>
              <button
                class="tool-button"
                type="button"
                :disabled="exportingScoreConfigs"
                @click="exportScoreConfigsToExcel"
              >
                <Download />
                {{ exportingScoreConfigs ? '导出中' : '导出' }}
              </button>
              <button
                v-if="editable.scoreConfigs && selectedScoreScopeId"
                class="tool-button danger score-scope-delete"
                type="button"
                title="删除特殊评分表"
                aria-label="删除特殊评分表"
                @click="removeScoreScope"
              >
                <Delete />
              </button>
            </div>
          </div>

          <div class="score-panels">
            <article
              v-for="config in currentScoreConfigs"
              :key="`${config.categoryId}-${config.role}`"
              class="panel-card score-config-card"
            >
              <div class="panel-heading">
                <div>
                  <h2>{{ roleLabels[config.role] }}</h2>
                </div>
                <div class="score-card-actions">
                  <span :class="['score-total-pill', { success: getScoreTotal(config) === 50, danger: getScoreTotal(config) !== 50 }]">
                    评分项 {{ getScoreTotal(config) }} / 50
                  </span>
                  <button
                    v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                    class="tool-button"
                    type="button"
                    :disabled="config.dimensions.length >= FLEXIBLE_DIMENSION_MAX"
                    @click="addScoreDimension(config)"
                  >
                    <Plus />
                    添加维度
                  </button>
                </div>
              </div>
              <p v-if="getScoreTotal(config) !== 50" class="score-warning">评分项合计需为 50</p>
              <label class="score-comment-limit">
                <span>评语字数下限</span>
                <span class="score-limit-field">
                  <input v-if="editable.scoreConfigs" v-model.number="config.minCommentLength" min="0" type="number" />
                  <strong v-else>{{ config.minCommentLength || 0 }}</strong>
                  <em>字</em>
                </span>
              </label>
              <div class="score-dimension-list">
                <article
                  v-for="(dimension, index) in config.dimensions"
                  :key="dimension.localId"
                  class="score-dimension-card"
                >
                  <div class="score-dimension-head">
                    <span class="score-dimension-index">{{ index + 1 }}.</span>
                    <input
                      v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                      v-model.trim="dimension.label"
                      class="score-dimension-name"
                      placeholder="维度名称"
                    />
                    <span v-else class="score-dimension-name readonly">{{ dimension.label }}</span>
                    <div v-if="isFlexibleScoreRole(config.role)" class="dimension-mode-switches">
                      <button
                        type="button"
                        :class="{ active: dimension.scored }"
                        :disabled="!editable.scoreConfigs"
                        @click="toggleDimensionScored(dimension)"
                      >
                        评分项
                      </button>
                      <button
                        type="button"
                        :class="{ active: dimension.checkbox }"
                        :disabled="!editable.scoreConfigs"
                        @click="toggleDimensionCheckbox(dimension)"
                      >
                        勾选项
                      </button>
                    </div>
                    <span v-else class="dimension-kind-text">评分项</span>
                    <label v-if="dimension.scored" class="score-dimension-score">
                      <input
                        v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                        v-model.number="dimension.maxScore"
                        min="1"
                        type="number"
                      />
                      <strong v-else>{{ dimension.maxScore }}</strong>
                      <span>分</span>
                    </label>
                    <button
                      v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                      class="icon-button score-dimension-remove"
                      type="button"
                      :disabled="config.dimensions.length <= FLEXIBLE_DIMENSION_MIN"
                      @click="removeScoreDimension(config, index)"
                    >
                      <Delete />
                    </button>
                  </div>

                  <div class="score-dimension-note">
                    <div v-if="dimension.checkbox" class="dimension-note-toggle">
                      <el-switch
                        v-model="dimension.noteEnabled"
                        :disabled="!editable.scoreConfigs || !isFlexibleScoreRole(config.role)"
                        size="small"
                      />
                      <span>补充评语</span>
                    </div>
                    <template v-if="dimension.noteEnabled">
                      <span>{{ !dimension.scored && !dimension.checkbox ? '输入提示' : '评语提示' }}</span>
                      <input
                        v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                        v-model.trim="dimension.notePrompt"
                        placeholder="描述本项关注点"
                      />
                      <em v-else>{{ dimension.notePrompt || '-' }}</em>
                      <label v-if="!dimension.scored && !dimension.checkbox" class="dimension-required-field">
                        <input
                          v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                          v-model="dimension.required"
                          type="checkbox"
                        />
                        <span>{{ dimension.required ? '必填' : '选填' }}</span>
                      </label>
                    </template>
                  </div>

                  <div v-if="dimension.checkbox" class="score-dimension-options">
                    <button
                      :class="['score-dimension-options-summary', { invalid: dimensionOptionCount(dimension) === 0 }]"
                      type="button"
                      @click="dimension.optionsOpen = !dimension.optionsOpen"
                    >
                      <span>选项配置</span>
                      <em>{{ dimensionOptionCount(dimension) }} 项 · {{ dimension.selectionMode === 'SINGLE' ? '单选' : '多选' }}{{ dimension.required ? ' · 必选' : '' }}</em>
                      <Right :class="['dimension-options-chevron', { open: dimension.optionsOpen }]" />
                    </button>
                    <div v-if="dimension.optionsOpen" class="score-dimension-options-body">
                      <div class="score-dimension-options-controls">
                        <label>
                          <span>选择方式</span>
                          <select
                            v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                            v-model="dimension.selectionMode"
                          >
                            <option value="MULTI">多选</option>
                            <option value="SINGLE">单选</option>
                          </select>
                          <strong v-else>{{ dimension.selectionMode === 'SINGLE' ? '单选' : '多选' }}</strong>
                        </label>
                        <label class="dimension-required-field">
                          <input
                            v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                            v-model="dimension.required"
                            type="checkbox"
                          />
                          <span>必选</span>
                        </label>
                      </div>
                      <div class="score-dimension-options-input">
                        <span>候选项</span>
                        <textarea
                          v-if="editable.scoreConfigs && isFlexibleScoreRole(config.role)"
                          v-model="dimension.optionsText"
                          rows="3"
                          placeholder="每行一个选项，可直接从表格粘贴"
                        />
                        <div v-else class="dimension-option-tags">
                          <span v-for="option in dimension.options || []" :key="option">{{ option }}</span>
                        </div>
                      </div>
                    </div>
                  </div>
                </article>
              </div>
            </article>
          </div>
        </section>

        <section v-if="activeTab === 'feedback'" class="tab-panel feedback-review-panel">
          <div class="feedback-review-shell">
            <div class="feedback-filter-bar">
              <label class="feedback-search-field">
                <Search />
                <input v-model.trim="feedbackFilters.keyword" placeholder="搜索匿名编号 / 短编号 / 风格" type="search" />
              </label>
              <label class="feedback-select-field">
                <span>评审桌</span>
                <select v-model="feedbackFilters.tableName">
                  <option v-for="option in feedbackTableOptions" :key="option" :value="option">{{ option }}</option>
                </select>
              </label>
              <label class="feedback-select-field">
                <span>评审类型</span>
                <select v-model="feedbackFilters.judgeType">
                  <option v-for="option in feedbackJudgeTypeOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
                </select>
              </label>
              <div v-if="!isFeedbackOnlyCompetition" class="feedback-advance-segments" aria-label="晋级筛选">
                <button
                  v-for="option in feedbackAdvanceOptions"
                  :key="option.value"
                  type="button"
                  :class="{ active: feedbackFilters.advanced === option.value }"
                  @click="feedbackFilters.advanced = option.value"
                >
                  {{ option.label }}
                </button>
              </div>
              <div class="feedback-status-segments">
                <button
                  v-for="option in feedbackStatusOptions"
                  :key="option.value"
                  type="button"
                  :class="{ active: feedbackFilters.status === option.value }"
                  @click="feedbackFilters.status = option.value"
                >
                  {{ option.label }}
                </button>
              </div>
            </div>

            <div class="feedback-split-layout">
              <section class="feedback-entry-list">
                <div class="feedback-entry-scroll">
                  <div v-if="feedbackReviewLoading" class="feedback-empty-state">正在加载反馈数据</div>
                  <div v-else-if="!feedbackFilteredEntries.length" class="feedback-empty-state">没有符合条件的酒款</div>
                  <template v-else>
                    <button
                      v-for="entry in feedbackPageEntries"
                      :key="feedbackEntryKey(entry)"
                      type="button"
                      :class="['feedback-entry-row', { active: feedbackEntryKey(entry) === feedbackEntryKey(selectedFeedbackEntry) }]"
                      @click="selectedFeedbackEntryKey = feedbackEntryKey(entry)"
                    >
                      <span>
                        <strong>{{ formatFeedbackEntryTitle(entry) }}</strong>
                        <small>{{ [entry.tableName, entry.categoryName, entry.style].filter(Boolean).join(' · ') }}</small>
                      </span>
                      <em>
                        <strong>{{ entry.consensusScore ?? '—' }}</strong>
                        <small :class="{ pending: entry.personalSubmitted < entry.personalTotal }">{{ entry.personalSubmitted }}/{{ entry.personalTotal }}</small>
                      </em>
                    </button>
                  </template>
                </div>
                <footer class="feedback-list-footer">
                  <span>首轮共 {{ feedbackServerMode ? feedbackServerTotal : feedbackFilteredEntries.length }} 款</span>
                  <div class="pager-buttons">
                    <button type="button" :disabled="feedbackPagination.page <= 1" @click="changeFeedbackPage(feedbackPagination.page - 1)">上一页</button>
                    <button
                      v-for="page in feedbackVisiblePages"
                      :key="page"
                      :class="{ active: feedbackPagination.page === page }"
                      type="button"
                      @click="changeFeedbackPage(page)"
                    >
                      {{ page }}
                    </button>
                    <button type="button" :disabled="feedbackPagination.page >= feedbackTotalPages" @click="changeFeedbackPage(feedbackPagination.page + 1)">下一页</button>
                  </div>
                  <label>
                    <span>每页</span>
                    <select v-model.number="feedbackPagination.pageSize" @change="changeFeedbackPageSize">
                      <option :value="20">20</option>
                      <option :value="50">50</option>
                      <option :value="100">100</option>
                    </select>
                  </label>
                </footer>
              </section>

              <section class="feedback-detail-panel">
                <template v-if="selectedFeedbackEntry">
                  <header class="feedback-detail-head">
                    <div class="feedback-detail-title">
                      <strong>{{ formatFeedbackEntryTitle(selectedFeedbackEntry) }}</strong>
                      <small>{{ [selectedFeedbackEntry.roundName || '首轮', selectedFeedbackEntry.tableName, selectedFeedbackEntry.categoryName, selectedFeedbackEntry.style].filter(Boolean).join(' · ') }}</small>
                    </div>
                    <button class="feedback-entry-detail-button" type="button" @click="openFeedbackEntryDetail(selectedFeedbackEntry)">
                      <Tickets />
                      <span>详情</span>
                    </button>
                  </header>

                  <div class="feedback-detail-body">
                    <section class="feedback-block">
                      <div class="feedback-block-title">
                        <h2>桌长最终意见</h2>
                        <button
                          v-if="selectedFeedbackEntry.captainOpinion?.editable"
                          class="feedback-edit-button"
                          type="button"
                          @click="openFeedbackCommentEditor('captain', selectedFeedbackEntry)"
                        >
                          <EditPen />
                          <span>编辑</span>
                        </button>
                      </div>
                      <article v-if="selectedFeedbackEntry.captainOpinion?.submitted" class="captain-opinion-card">
                          <div class="captain-opinion-meta">
                            <span>桌长 <strong>{{ selectedFeedbackEntry.captainOpinion.captainName || '未知桌长' }}</strong></span>
                            <span>共识分 <strong class="score-highlight">{{ selectedFeedbackEntry.captainOpinion.consensusScore }}</strong> / {{ selectedFeedbackEntry.captainOpinion.maxConsensus || 50 }}</span>
                            <em v-if="!isFeedbackOnlyCompetition" :class="{ advanced: selectedFeedbackEntry.captainOpinion.advanced }">{{ selectedFeedbackEntry.captainOpinion.advanced ? '已晋级' : '未晋级' }}</em>
                            <small>提交于 {{ formatFeedbackTime(selectedFeedbackEntry.captainOpinion.submittedAt) }}</small>
                            <small>评语 {{ formatCommentCount(selectedFeedbackEntry.captainOpinion.commentCharCount) }}</small>
                          </div>
                        <p>{{ selectedFeedbackEntry.captainOpinion.comments || '暂无综合评语' }}</p>
                      </article>
                      <article v-else class="captain-missing-card">
                        <Warning />
                        <span>桌长尚未提交最终意见</span>
                      </article>
                    </section>

                    <section class="feedback-block">
                      <div class="feedback-block-title">
                        <h2>评审原始评分</h2>
                        <span>{{ selectedFeedbackEntry.personalSubmitted }} / {{ selectedFeedbackEntry.personalTotal }} 已提交</span>
                      </div>
                      <div class="judge-score-list">
                        <article
                          v-for="judge in selectedFeedbackEntry.judges"
                          :key="`${selectedFeedbackEntry.beerUuid}-${judge.judgePublicId || judge.judgeName}-${judge.role}`"
                          :class="['judge-score-card', { missing: !judge.scored }]"
                        >
                          <header>
                            <span>
                              <strong>{{ judge.judgeName }}</strong>
                              <small :class="{ captain: judge.role === 'CAPTAIN' }">{{ judge.roleLabel || feedbackRoleLabel(judge.role) }}</small>
                              <em v-if="feedbackJudgeAnomalyLabel(judge.anomaly)" :class="['judge-anomaly', judge.anomaly]">{{ feedbackJudgeAnomalyLabel(judge.anomaly) }}</em>
                            </span>
                            <span v-if="judge.scored" class="judge-score-meta">
                              <small>提交于 {{ formatFeedbackTime(judge.submittedAt) }}</small>
                              <small v-if="judge.durationSeconds">用时 {{ formatJudgeDuration(judge.durationSeconds) }}</small>
                              <small>评语 {{ formatCommentCount(judge.commentCharCount) }}</small>
                              <strong>总分 {{ judge.totalScore }} / {{ judge.maxTotal || 50 }}</strong>
                              <button
                                v-if="judge.editable"
                                class="feedback-edit-button compact"
                                type="button"
                                @click="openFeedbackCommentEditor('judge', selectedFeedbackEntry, judge)"
                              >
                                <EditPen />
                                <span>编辑</span>
                              </button>
                            </span>
                          </header>
                          <p v-if="!judge.scored" class="judge-missing-text">该评审尚未提交个人评分</p>
                          <div v-else class="judge-dimension-list">
                            <div v-for="dimension in judge.dimensions" :key="dimension.key || dimension.label" class="judge-dimension-row">
                              <span>{{ dimension.label || dimension.key }}</span>
                              <div v-if="isDimensionCheckbox(dimension)" class="feedback-check-value">
                                <strong v-if="isDimensionScored(dimension)">{{ dimension.score }} / {{ dimension.maxScore }}</strong>
                                <div class="feedback-option-tags">
                                  <span v-for="option in dimension.selectedOptions || []" :key="option">{{ option }}</span>
                                  <span v-if="!(dimension.selectedOptions || []).length" class="empty">未选择</span>
                                </div>
                              </div>
                              <strong v-else>{{ feedbackDimensionValue(dimension) }}</strong>
                              <p v-if="isDimensionScored(dimension) || isDimensionCheckbox(dimension)">{{ dimension.note }}</p>
                            </div>
                          </div>
                        </article>
                      </div>
                    </section>

                    <section v-if="selectedFeedbackIssues.length" class="feedback-block">
                      <h2 class="feedback-issue-title">复核提示</h2>
                      <ul class="feedback-issue-list">
                        <li v-for="issue in selectedFeedbackIssues" :key="issue.message" :class="issue.severity">
                          <Warning />
                          <span>{{ issue.message }}</span>
                        </li>
                      </ul>
                    </section>
                  </div>
                </template>
                <div v-else class="feedback-empty-state">选择左侧酒款查看反馈详情</div>
              </section>
            </div>
          </div>
        </section>

        <section v-if="activeTab === 'performance'" class="tab-panel performance-review-panel">
          <JudgePerformancePanel :competition="competition" />
        </section>

        <section v-if="activeTab === 'results'" class="tab-panel">
          <div class="results-workbench">
            <article v-if="!isFeedbackOnlyCompetition" class="panel-card award-table-card">
              <div class="panel-heading">
                <h2>获奖名单</h2>
                <span>{{ awardDrafts.length }} 项</span>
              </div>
              <div v-if="awardDrafts.length && !championAwards.length" class="award-missing-banner">
                <Warning />
                <span>缺少全场总冠军，请锁定决赛轮后重新生成奖项</span>
              </div>
              <div v-if="awardRows.length" class="award-result-table">
                <div class="award-result-row table-head">
                  <span>奖项</span>
                  <span>组别</span>
                  <span>获奖酒款</span>
                  <span>状态</span>
                  <span>奖状</span>
                  <span>奖状上传</span>
                </div>
                <div
                  v-for="award in awardRows"
                  :key="`${award.awardType}-${award.categoryId || 'all'}-${award.rankNo}`"
                  :class="['award-result-row', { champion: award.awardType === 'CHAMPION' }]"
                >
                  <div class="award-name-cell">
                    <strong>{{ award.awardName || '奖项' }}</strong>
                    <small v-if="award.awardType === 'CHAMPION'">全场</small>
                  </div>
                  <span :title="formatAwardScope(award)">{{ formatAwardScope(award) }}</span>
                  <el-select
                    v-model="award.beerEntryId"
                    class="award-select"
                    clearable
                    filterable
                    teleported
                    popper-class="award-select-popper"
                    :disabled="!canEditAwardSelection(award)"
                  >
                    <el-option
                      v-if="award.awardType !== 'CHAMPION'"
                      label="不设置此奖项"
                      :value="null"
                    />
                    <el-option
                      v-for="entry in awardEntryOptions(award)"
                      :key="entry.id"
                      :label="formatAwardEntryLabel(entry)"
                      :value="entry.id"
                    />
                  </el-select>
                  <em :class="['award-status-pill', award.status]">{{ formatAwardStatus(award) }}</em>
                  <div class="award-certificate-cell">
                    <strong :class="{ uploaded: award.certificateUploaded }">
                      {{ award.certificateUploaded ? '已上传' : '未上传' }}
                    </strong>
                    <small v-if="award.certificateFilename" :title="award.certificateFilename">{{ award.certificateFilename }}</small>
                  </div>
                  <div class="award-row-actions">
                    <button
                      v-if="award.certificateUploaded"
                      type="button"
                      :disabled="isCertificateActionBusy(award)"
                      @click="previewAwardCertificate(award)"
                    >
                      预览
                    </button>
                    <button
                      type="button"
                      :disabled="isCertificateActionBusy(award) || !canUploadAwardCertificate(award)"
                      class="award-upload-icon-button"
                      :title="canUploadAwardCertificate(award) ? (award.certificateUploaded ? '更换奖状' : '上传奖状') : '确认奖项后上传奖状'"
                      :aria-label="award.certificateUploaded ? '更换奖状' : '上传奖状'"
                      @click="chooseAwardCertificate(award)"
                    >
                      +
                    </button>
                    <button
                      v-if="award.certificateUploaded"
                      type="button"
                      :disabled="isCertificateActionBusy(award)"
                      @click="deleteAwardCertificateAction(award)"
                    >
                      删除
                    </button>
                  </div>
                </div>
              </div>
              <p v-else class="empty-line">锁定决赛轮后生成奖项</p>
              <input ref="awardCertificateInput" class="file-input" type="file" accept="application/pdf,image/png,image/jpeg,.pdf,.png,.jpg,.jpeg" @change="handleAwardCertificateSelected" />
            </article>

            <article v-else class="panel-card result-check-card feedback-result-card">
              <div class="panel-heading">
                <h2>诊断结果</h2>
                <span>{{ feedbackFinalizedCount }} / {{ feedbackEntryCount }} 款</span>
              </div>
              <div class="diagnosis-summary">
                <strong>{{ feedbackPublishSummary }}</strong>
              </div>
            </article>

            <article class="panel-card result-check-card">
              <div class="panel-heading">
                <h2>发布前检查</h2>
                <span>{{ resultChecks.filter((item) => item.done).length }} / {{ resultChecks.length }}</span>
              </div>
              <div class="check-list">
                <div v-for="check in resultChecks" :key="check.label" :class="['check-item', check.done ? 'done' : 'pending']">
                  <CircleCheck v-if="check.done" />
                  <Warning v-else />
                  <span>{{ check.label }}</span>
                  <strong>{{ check.done ? '通过' : '待处理' }}</strong>
                </div>
                <div v-if="!isFeedbackOnlyCompetition" :class="['check-item', certificateCheck.done ? 'done' : 'pending', 'optional']">
                  <CircleCheck v-if="certificateCheck.done" />
                  <Warning v-else />
                  <span>{{ certificateCheck.label }}</span>
                  <strong>{{ certificateCheck.status }}</strong>
                </div>
              </div>
              <div class="result-action-panel">
                <h3>发布管理</h3>
                <button
                  v-if="showGenerateAwardsAction"
                  class="tool-button"
                  type="button"
                  :disabled="!canGenerateAwards"
                  :title="generateAwardsDisabledReason"
                  @click="generateAwardsAction"
                >
                  {{ awardDrafts.length ? '重新生成获奖名单' : '生成获奖名单' }}
                </button>
                <button
                  v-if="showConfirmAwardsAction"
                  class="tool-button primary"
                  type="button"
                  :disabled="!canConfirmAwards"
                  :title="confirmAwardsDisabledReason"
                  @click="confirmAwardsAction"
                >
                  确认获奖名单
                </button>
                <button class="tool-button" type="button" @click="downloadScoringData">导出评分数据</button>
                <button
                  v-if="showPublishResultsAction"
                  class="tool-button primary"
                  type="button"
                  :disabled="!canPublishResults"
                  :title="publishResultsDisabledReason"
                  @click="publishResultsAction"
                >
                  {{ isFeedbackOnlyCompetition ? '发布诊断结果' : '发布结果' }}
                </button>
                <p v-if="!showGenerateAwardsAction && !showConfirmAwardsAction && !showPublishResultsAction">
                  结果已发布，当前只需要按获奖名单补充奖状
                </p>
              </div>
            </article>
          </div>

          <article v-if="!isFeedbackOnlyCompetition" class="panel-card path-audit-card">
            <div class="panel-heading">
              <div>
                <h2>晋级路径核验</h2>
                <span>{{ roundRestructureText ? `${roundRestructureText} -> 奖项` : '暂无轮次路径' }}</span>
              </div>
              <button class="path-toggle" type="button" @click="pathAuditOpen = !pathAuditOpen">
                {{ pathAuditOpen ? '收起' : `展开 ${resultPathEntries.length} 条` }}
              </button>
            </div>
            <div v-if="pathAuditOpen" class="path-table">
              <div class="table-head">
                <span>匿名编号</span>
                <span>组别</span>
                <span>路径</span>
                <span>奖项</span>
              </div>
              <div v-for="entry in resultPathEntries" :key="entry.uuid" class="table-row">
                <strong>{{ entry.uuid }}</strong>
                <span>{{ entry.categoryName }}</span>
                <span>{{ getEntryPath(entry.uuid) }}</span>
                <span>{{ getEntryAward(entry.uuid) || '候选' }}</span>
              </div>
            </div>
          </article>
        </section>
      </main>
    </section>

    <section v-else class="not-found">
      <h1>{{ loading ? '正在加载比赛' : '没有找到比赛' }}</h1>
      <button class="tool-button primary" type="button" @click="router.push('/admin/competitions')">返回台账</button>
    </section>

    <Teleport to="body">
      <div v-if="publishRegistrationConfirmOpen" class="stage-confirm-backdrop" @click.self="closePublishRegistrationConfirm">
        <section class="stage-confirm-dialog" role="dialog" aria-modal="true" aria-labelledby="publish-registration-title">
          <header>
            <span class="confirm-kicker">开放报名</span>
            <h2 id="publish-registration-title">确认发布报名？</h2>
          </header>
          <p class="confirm-copy">
            发布后，厂牌端将展示本场比赛并允许报名参赛，发布前请确认报名时间、投递组别和风格库已经核对完成
          </p>
          <div class="confirm-summary">
            <span>
              <small>比赛</small>
              <strong>{{ competition?.name || '-' }}</strong>
            </span>
            <span>
              <small>报名截止</small>
              <strong>{{ competition?.registrationDeadline ? formatDateTime(competition.registrationDeadline) : '-' }}</strong>
            </span>
            <span>
              <small>开放准备</small>
              <strong>{{ registrationReadyCount }} / {{ registrationRequiredChecks.length }}</strong>
            </span>
            <span v-if="beerCoinApplicable">
              <small>啤酒币</small>
              <strong>{{ beerCoinWalletBalanceText }} / 发布扣 1 枚</strong>
            </span>
          </div>
          <footer>
            <button class="confirm-button ghost" type="button" :disabled="publishRegistrationLoading" @click="closePublishRegistrationConfirm">取消</button>
            <button class="confirm-button primary" type="button" :disabled="publishRegistrationLoading" @click="confirmPublishRegistration">
              {{ publishRegistrationLoading ? '发布中' : '确认发布' }}
              <Right />
            </button>
          </footer>
        </section>
      </div>

      <div v-if="closeRegistrationConfirmOpen" class="stage-confirm-backdrop" @click.self="closeRegistrationConfirm">
        <section class="stage-confirm-dialog warning" role="dialog" aria-modal="true" aria-labelledby="close-registration-title">
          <header>
            <span class="confirm-kicker">截止报名</span>
            <h2 id="close-registration-title">确认截止报名？</h2>
          </header>
          <p class="confirm-copy">
            截止后，厂牌端将停止接收新的报名提交，已报名酒款仍会保留在后台，后续可继续处理支付、入库和评审准备
          </p>
          <div class="confirm-summary">
            <span>
              <small>比赛</small>
              <strong>{{ competition?.name || '-' }}</strong>
            </span>
            <span>
              <small>已报名</small>
              <strong>{{ competition?.entriesSummary?.registered ?? competition?.entriesSummary?.total ?? 0 }} 款</strong>
            </span>
            <span>
              <small>原截止时间</small>
              <strong>{{ competition?.registrationDeadline ? formatDateTime(competition.registrationDeadline) : '-' }}</strong>
            </span>
          </div>
          <footer>
            <button class="confirm-button ghost" type="button" :disabled="closeRegistrationLoading" @click="closeRegistrationConfirm">取消</button>
            <button class="confirm-button primary" type="button" :disabled="closeRegistrationLoading" @click="confirmCloseRegistration">
              {{ closeRegistrationLoading ? '截止中' : '截止报名' }}
              <Right />
            </button>
          </footer>
        </section>
      </div>

      <div v-if="roundPublishConfirmOpen" class="stage-confirm-backdrop" @click.self="closeRoundPublishConfirm">
        <section class="stage-confirm-dialog" role="dialog" aria-modal="true" aria-labelledby="round-publish-confirm-title">
          <header>
            <span class="confirm-kicker">轮次发布</span>
            <h2 id="round-publish-confirm-title">确认发布当前轮次？</h2>
          </header>
          <p class="confirm-copy">{{ roundPublishConfirmCopy }}</p>
          <div class="confirm-summary">
            <span>
              <small>当前轮次</small>
              <strong>{{ currentRound?.name || '-' }}</strong>
            </span>
            <span>
              <small>发布对象</small>
              <strong>{{ currentRoundPublishTarget }}</strong>
            </span>
            <span>
              <small>桌数/酒款</small>
              <strong>{{ currentRoundTables.length }} 桌 / {{ currentRoundEntryCount }} 款</strong>
            </span>
          </div>
          <footer>
            <button class="confirm-button ghost" type="button" :disabled="roundPublishLoading" @click="closeRoundPublishConfirm">取消</button>
            <button class="confirm-button primary" type="button" :disabled="roundPublishLoading" @click="confirmPublishCurrentRound">
              {{ roundPublishLoading ? '发布中' : '确认发布' }}
              <Right />
            </button>
          </footer>
        </section>
      </div>

      <div v-if="roundPublishBlockedDialogOpen" class="stage-confirm-backdrop" @click.self="closeRoundPublishBlockedDialog">
        <section class="stage-confirm-dialog warning" role="dialog" aria-modal="true" aria-labelledby="round-publish-blocked-title">
          <header>
            <span class="confirm-kicker">发布检查</span>
            <h2 id="round-publish-blocked-title">暂不能发布当前轮次</h2>
          </header>
          <p class="confirm-copy">
            {{ roundPublishBlockedMessage }}
          </p>
          <div class="confirm-summary">
            <span>
              <small>当前轮次</small>
              <strong>{{ currentRound?.name || '-' }}</strong>
            </span>
            <span>
              <small>发布对象</small>
              <strong>{{ currentRoundPublishTarget }}</strong>
            </span>
            <span>
              <small>处理项</small>
              <strong>{{ roundPublishBlockedMessage }}</strong>
            </span>
          </div>
          <footer>
            <button class="confirm-button primary" type="button" @click="closeRoundPublishBlockedDialog">
              我知道了
            </button>
          </footer>
        </section>
      </div>

      <div v-if="roundLockConfirmOpen" class="stage-confirm-backdrop" @click.self="closeRoundLockConfirm">
        <section class="stage-confirm-dialog warning" role="dialog" aria-modal="true" aria-labelledby="round-lock-confirm-title">
          <header>
            <span class="confirm-kicker">轮次锁定</span>
            <h2 id="round-lock-confirm-title">{{ roundLockConfirmTitle }}</h2>
          </header>
          <p class="confirm-copy">
            {{ roundLockConfirmCopy }}
          </p>
          <div class="confirm-summary">
            <span>
              <small>锁定轮次</small>
              <strong>{{ roundLockTargetRound?.name || '-' }}</strong>
            </span>
            <span>
              <small>轮次类型</small>
              <strong>{{ roundLockTargetIsTerminal ? '决赛轮' : (roundLockTargetRound?.type === 'SCORE' ? '评分轮' : '排序轮') }}</strong>
            </span>
            <span>
              <small>桌数/酒款</small>
              <strong>{{ roundLockTargetTables.length }} 桌 / {{ roundLockTargetEntryCount }} 款</strong>
            </span>
          </div>
          <footer>
            <button class="confirm-button ghost" type="button" :disabled="roundLockLoading" @click="closeRoundLockConfirm">取消</button>
            <button class="confirm-button primary" type="button" :disabled="roundLockLoading" @click="confirmLockCurrentRound">
              {{ roundLockLoading ? '锁定中' : '确认锁定' }}
              <Right />
            </button>
          </footer>
        </section>
      </div>

      <div v-if="firstRoundCompleteConfirmOpen" class="stage-confirm-backdrop" @click.self="closeFirstRoundCompleteConfirm">
        <section class="stage-confirm-dialog warning" role="dialog" aria-modal="true" aria-labelledby="first-round-complete-title">
          <header>
            <span class="confirm-kicker">首轮锁定</span>
            <h2 id="first-round-complete-title">确认首轮完成？</h2>
          </header>
          <p class="confirm-copy">
            {{ isFeedbackOnlyCompetition ? '确认后将锁定首轮诊断结果，请确认所有评分和桌长综合评语已经核对无误' : '确认后将锁定首轮，并生成晋级酒款，请确认所有评分和桌长汇总已经核对无误' }}
          </p>
          <div class="confirm-summary">
            <span>
              <small>当前轮次</small>
              <strong>{{ currentRound?.name || '首轮' }}</strong>
            </span>
            <span v-if="!isFeedbackOnlyCompetition">
              <small>晋级酒款</small>
              <strong>{{ firstRoundCompletionStatus.advancedCount }} 款</strong>
            </span>
            <span>
              <small>桌数/酒款</small>
              <strong>{{ currentRoundTables.length }} 桌 / {{ currentRoundEntryCount }} 款</strong>
            </span>
          </div>
          <footer>
            <button class="confirm-button ghost" type="button" :disabled="firstRoundCompleteLoading" @click="closeFirstRoundCompleteConfirm">再核对</button>
            <button class="confirm-button primary" type="button" :disabled="firstRoundCompleteLoading" @click="confirmCompleteFirstRound">
              {{ firstRoundCompleteLoading ? '锁定中' : '确认完成' }}
              <Right />
            </button>
          </footer>
        </section>
      </div>

      <div v-if="businessConfirm.open" class="stage-confirm-backdrop" @click.self="closeBusinessConfirm">
        <section :class="['stage-confirm-dialog', businessConfirm.tone]" role="dialog" aria-modal="true" aria-labelledby="business-confirm-title">
          <header>
            <span class="confirm-kicker">{{ businessConfirm.kicker }}</span>
            <h2 id="business-confirm-title">{{ businessConfirm.title }}</h2>
          </header>
          <p class="confirm-copy">{{ businessConfirm.copy }}</p>
          <div class="confirm-summary">
            <span v-for="item in businessConfirm.summary" :key="item.label">
              <small>{{ item.label }}</small>
              <strong>{{ item.value }}</strong>
            </span>
          </div>
          <label v-if="businessConfirm.boxNumberLabel" class="confirm-reason">
            <span>{{ businessConfirm.boxNumberLabel }}</span>
            <input
              v-model.trim="businessConfirm.boxNumber"
              maxlength="20"
              list="competition-box-number-options"
              :placeholder="businessConfirm.boxNumberPlaceholder"
            />
          </label>
          <label v-if="businessConfirm.reasonLabel" class="confirm-reason">
            <span>{{ businessConfirm.reasonLabel }}</span>
            <textarea v-model.trim="businessConfirm.reason" :placeholder="businessConfirm.reasonPlaceholder" :maxlength="businessConfirm.reasonMaxLength"></textarea>
          </label>
          <label v-if="businessConfirm.deadlineLabel" class="confirm-reason confirm-date-field">
            <span>{{ businessConfirm.deadlineLabel }}</span>
            <input v-model="businessConfirm.deadlineValue" type="datetime-local" />
          </label>
          <footer>
            <button class="confirm-button ghost" type="button" :disabled="businessConfirm.loading" @click="closeBusinessConfirm">
              {{ businessConfirm.cancelText }}
            </button>
            <button class="confirm-button primary" type="button" :disabled="businessConfirm.loading || businessConfirmReasonInvalid || businessConfirmDeadlineInvalid" @click="confirmBusinessAction">
              {{ businessConfirm.loading ? businessConfirm.loadingText : businessConfirm.confirmText }}
              <Right />
            </button>
          </footer>
        </section>
      </div>
    </Teleport>

    <CreateRoundWizard
      :open="createRoundDialogOpen"
      :next-round-name="nextRoundName"
      :advanced-pool="createRoundCandidatePool"
      :advanced-category-stats="advancedCategoryStats"
      :target-mode="createRoundForm.targetMode"
      :target-count="createRoundForm.targetCount"
      :table-count="createRoundForm.tableCount"
      :target-options="createRoundTargetOptions"
      :early-draft="createNextRoundIsEarlyDraft"
      @update:target-mode="updateCreateRoundTargetMode"
      @update:target-count="createRoundForm.targetCount = $event"
      @update:table-count="createRoundForm.tableCount = $event"
      @close="closeCreateRoundDialog"
      @finish="finishCreateRound"
    />

    <el-dialog
      v-model="entryAutoAssignDialogOpen"
      class="entry-auto-assign-dialog-shell"
      width="480px"
      :title="entryAutoAssignTable ? `${entryAutoAssignTable.name} · 酒款分配` : '酒款分配'"
      align-center
      destroy-on-close
    >
      <div class="entry-auto-assign-dialog">
        <div class="entry-assign-mode-switch" aria-label="分配方式">
          <button
            :class="{ active: entryAutoAssignForm.mode === 'quick' }"
            type="button"
            @click="entryAutoAssignForm.mode = 'quick'"
          >
            快速分配
          </button>
          <button
            :class="{ active: entryAutoAssignForm.mode === 'codes' }"
            type="button"
            @click="entryAutoAssignForm.mode = 'codes'"
          >
            编号分配
          </button>
          <button
            :class="{ active: entryAutoAssignForm.mode === 'box' }"
            type="button"
            @click="entryAutoAssignForm.mode = 'box'"
          >
            箱号分配
          </button>
        </div>

        <template v-if="entryAutoAssignForm.mode === 'quick'">
          <label class="entry-auto-assign-field">
            <span>范围</span>
            <el-select
              v-model="entryAutoAssignForm.categoryId"
              placeholder="选择范围"
              popper-class="entry-auto-assign-popper"
              style="width: 100%"
            >
              <el-option
                v-for="option in entryAutoAssignCategoryOptions"
                :key="option.id"
                :label="option.name"
                :value="option.id"
              >
                <div class="entry-auto-assign-option">
                  <span>{{ option.name }}</span>
                  <small>{{ option.unassigned }} 款可用</small>
                </div>
              </el-option>
            </el-select>
          </label>

          <label class="entry-auto-assign-field compact">
            <span>数量</span>
            <el-input-number
              v-model="entryAutoAssignForm.quantity"
              :min="1"
              :max="Math.max(entryAutoAssignStats.unassigned, 1)"
              controls-position="right"
            />
          </label>

          <div class="entry-auto-assign-stats">
            <span><strong>{{ entryAutoAssignStats.total }}</strong>总计</span>
            <span><strong>{{ entryAutoAssignStats.unassigned }}</strong>未分配</span>
            <span class="highlight"><strong>{{ entryAutoAssignStats.adding }}</strong>本次加入</span>
          </div>
        </template>

        <template v-else-if="entryAutoAssignForm.mode === 'codes'">
          <label class="entry-code-assign-field">
            <span>参赛编号</span>
            <textarea
              v-model="entryAutoAssignForm.codes"
              rows="5"
              placeholder="输入参赛编号，使用空格或换行分隔"
              spellcheck="false"
            />
          </label>
          <div class="entry-code-assign-summary">
            <span><strong>{{ entryCodeAssignPreview.inputCount }}</strong>已输入</span>
            <span class="highlight"><strong>{{ entryCodeAssignPreview.entries.length }}</strong>可分配</span>
          </div>
          <div v-if="entryCodeAssignPreview.issues.length" class="entry-code-assign-issues">
            <p v-for="issue in entryCodeAssignPreview.issues" :key="issue">{{ issue }}</p>
          </div>
        </template>

        <template v-else>
          <label class="entry-code-assign-field">
            <span>箱号</span>
            <el-select
              v-model="entryAutoAssignForm.boxNumber"
              filterable
              allow-create
              default-first-option
              clearable
              placeholder="输入或选择箱号"
              popper-class="entry-auto-assign-popper"
              style="width: 100%"
            >
              <el-option v-for="boxNumber in entryBoxNumberOptions" :key="boxNumber" :label="boxNumber" :value="boxNumber" />
            </el-select>
          </label>
          <div class="entry-code-assign-summary">
            <span><strong>{{ entryBoxAssignPreview.total }}</strong>箱内酒款</span>
            <span><strong>{{ entryBoxAssignPreview.assigned }}</strong>已分配</span>
            <span class="highlight"><strong>{{ entryBoxAssignPreview.entries.length }}</strong>本次加入</span>
          </div>
        </template>
      </div>

      <template #footer>
        <div class="dialog-actions">
          <button class="tool-button" type="button" @click="closeEntryAutoAssignDialog">取消</button>
          <button
            class="tool-button primary"
            type="button"
            :disabled="entryAutoAssignSubmitDisabled"
            @click="confirmEntryAutoAssign"
          >
            {{ entryAutoAssignForm.mode === 'quick' ? '快速分配' : '分配' }}
          </button>
        </div>
      </template>
    </el-dialog>

    <el-dialog
      v-model="roundScoreDetailDialogOpen"
      class="round-score-detail-dialog-shell"
      width="980px"
      :title="roundDetailDialogTitle"
      align-center
      destroy-on-close
    >
      <div v-if="roundScoreDetailTable" class="round-score-detail-dialog">
        <section v-if="isRoundScoreDetailRanking" class="score-detail-summary ranking-detail-summary">
          <span>
            <small>桌长</small>
            <strong>{{ roundRankingDetailStats.captainName }}</strong>
          </span>
          <span>
            <small>候选酒款</small>
            <strong>{{ roundRankingDetailStats.candidateCount }} 款</strong>
          </span>
          <span>
            <small>{{ roundRankingDetailStats.targetLabel }}</small>
            <strong>{{ roundRankingDetailStats.filledCount }} / {{ roundRankingDetailStats.targetCount }}</strong>
          </span>
          <span>
            <small>轮次状态</small>
            <strong>{{ roundRankingDetailStats.statusText }}</strong>
          </span>
        </section>

        <template v-if="isRoundScoreDetailRanking">
          <section
            v-for="group in roundRankingDetailSections"
            :key="group.categoryId"
            class="ranking-detail-slots"
          >
            <header>
              <h3>{{ group.heading }}</h3>
              <span>{{ group.statusText }}</span>
            </header>
            <article
              v-for="slot in group.slots"
              :key="slot.rank"
              :class="{ filled: slot.uuid, actionable: Boolean(slot.uuid) }"
              :role="slot.uuid ? 'button' : undefined"
              :tabindex="slot.uuid ? 0 : undefined"
              :title="slot.uuid ? '查看酒款信息与评语' : undefined"
              @click="slot.uuid && openRoundEntryInspect(slot.uuid, { awardLabel: slot.label, awardGroup: group.categoryName })"
              @keydown.enter.prevent="slot.uuid && openRoundEntryInspect(slot.uuid, { awardLabel: slot.label, awardGroup: group.categoryName })"
              @keydown.space.prevent="slot.uuid && openRoundEntryInspect(slot.uuid, { awardLabel: slot.label, awardGroup: group.categoryName })"
            >
              <strong>{{ slot.label }}</strong>
              <span>{{ slot.entryName }}</span>
              <small>{{ slot.entryMeta }}</small>
            </article>
          </section>

          <section class="ranking-detail-candidates">
            <header>
              <h3>本桌候选酒款</h3>
              <span>{{ roundScoreDetailEntries.length }} 款</span>
            </header>
            <button
              v-for="entry in roundScoreDetailEntries"
              :key="entry.uuid"
              class="ranking-detail-candidate"
              type="button"
              @click="openRoundEntryInspect(entry.uuid)"
            >
              <strong>{{ entry.name }}</strong>
              <span>{{ entry.shortCode || entry.uuid }}</span>
              <small>{{ entry.categoryName }}</small>
            </button>
          </section>
        </template>

        <section v-else class="score-detail-summary">
          <span>
            <small>个人评分</small>
            <strong>{{ roundScoreDetailStats.submitted }} / {{ roundScoreDetailStats.total }}</strong>
          </span>
          <span>
            <small>桌长共识</small>
            <strong>{{ roundScoreDetailCaptainStats.consensus.submitted }} / {{ roundScoreDetailCaptainStats.consensus.total }}</strong>
          </span>
          <span v-if="!isFeedbackOnlyCompetition">
            <small>选择晋级</small>
            <strong>{{ roundScoreDetailCaptainStats.advance.submitted }} / {{ roundScoreDetailCaptainStats.advance.total }}</strong>
          </span>
          <span>
            <small>同桌确认</small>
            <strong>{{ roundScoreDetailConfirmationText }}</strong>
          </span>
          <span v-if="roundScoreDetailTable?.confirmationOverrideFlag" class="pending-judge-summary">
            <small>现场确认</small>
            <strong>{{ roundScoreDetailTable.confirmationOverrideReason || '已处理' }}</strong>
          </span>
          <span class="pending-judge-summary">
            <small>未完成评分评审</small>
            <strong>{{ roundScoreDetailStats.pendingJudgeNames || '无' }}</strong>
          </span>
          <span>
            <small>酒款</small>
            <strong>{{ roundScoreDetailEntries.length }} 款</strong>
          </span>
        </section>

        <section v-if="!isRoundScoreDetailRanking" class="round-score-detail-entries">
          <header>
            <h3>本桌酒款</h3>
            <span v-if="!isFeedbackOnlyCompetition">已晋级 {{ roundScoreDetailAdvancedEntries.length }} / {{ roundScoreDetailCaptainStats.advance.total }} 款</span>
            <span v-else>{{ roundScoreDetailEntries.length }} 款</span>
          </header>
          <div v-if="roundScoreDetailEntries.length" class="round-score-detail-entry-grid">
            <button
              v-for="entry in roundScoreDetailEntries"
              :key="entry.uuid"
              :class="['round-score-detail-entry', { advanced: entry.advanced }]"
              type="button"
              @click="openRoundEntryInspect(entry.uuid)"
            >
              <span class="round-score-detail-entry-main">
                <strong>{{ entry.name }}</strong>
                <small>{{ [entry.shortCode || entry.uuid, entry.categoryName].filter(Boolean).join(' · ') }}</small>
              </span>
              <em v-if="!isFeedbackOnlyCompetition" :class="{ advanced: entry.advanced }">{{ entry.advanced ? '已晋级' : '未晋级' }}</em>
              <em v-else class="open">查看</em>
              <Right class="round-score-detail-entry-icon" />
            </button>
          </div>
          <p v-else class="round-score-detail-advanced-empty">本桌暂无酒款</p>
        </section>

        <button
          v-if="canOverrideRoundScoreConfirmation"
          class="tool-button primary confirmation-override-button"
          type="button"
          @click="overrideRoundScoreConfirmation"
        >
          现场确认
        </button>

        <section v-if="!isRoundScoreDetailRanking" class="score-detail-progress-list">
          <article
            v-for="judge in roundScoreDetailJudges"
            :key="judge.judgePublicId || judge.judgeName"
            :class="['score-detail-progress-row', { pending: hasJudgeDetailPendingTasks(judge), captain: isCaptainDetailJudge(judge) }]"
          >
            <div class="score-detail-judge-name">
              <strong>{{ judge.judgeName }}</strong>
              <small>{{ judge.roleLabel }}</small>
            </div>
            <div class="score-detail-task-list">
              <div
                v-for="task in buildJudgeDetailTasks(judge)"
                :key="task.key"
                :class="['score-detail-task', { pending: task.remaining > 0 }]"
              >
                <small>{{ task.label }}</small>
                <div class="score-detail-progress-track" :aria-label="`${judge.judgeName}${task.label}进度`">
                  <i :style="{ width: `${task.progress}%` }"></i>
                </div>
                <span>{{ task.submitted }} / {{ task.total }}</span>
                <em>{{ task.statusText }}</em>
              </div>
            </div>
          </article>
        </section>
      </div>
    </el-dialog>

    <el-dialog
      v-model="roundEntryInspectOpen"
      class="round-entry-inspect-dialog-shell"
      width="min(1120px, 94vw)"
      align-center
      append-to-body
      destroy-on-close
    >
      <template #header>
        <div class="round-entry-inspect-head">
          <div class="round-entry-inspect-title">
            <strong>{{ roundEntryInspectTitle }}</strong>
            <small>{{ roundEntryInspectMeta || '-' }}</small>
          </div>
          <div class="round-entry-inspect-actions">
            <button
              class="tool-button"
              type="button"
              :disabled="!roundEntryInspectContext?.beerEntryId"
              @click="jumpToRoundEntryManagement"
            >
              <Tickets />
              <span>报名详情</span>
            </button>
            <button class="tool-button primary" type="button" @click="jumpToRoundEntryFeedbackReview">
              <EditPen />
              <span>评语复核</span>
            </button>
          </div>
        </div>
      </template>

      <div v-if="roundEntryInspectLoading" class="round-entry-inspect-loading">正在加载酒款信息与评审意见</div>
      <div v-else class="round-entry-inspect-layout">
        <aside class="round-entry-inspect-side">
          <section class="round-entry-inspect-card">
            <header>
              <h3>{{ isRoundScoreDetailRanking ? '评分与名次' : '评分结果' }}</h3>
              <span>{{ [roundEntryInspectFeedback?.roundName, roundEntryInspectFeedback?.tableName].filter(Boolean).join(' · ') || [roundEntryInspectContext?.roundName, roundEntryInspectContext?.tableName].filter(Boolean).join(' · ') || '-' }}</span>
            </header>
            <div class="round-entry-inspect-result">
              <span>
                <small>共识分</small>
                <strong>{{ roundEntryInspectFeedback?.consensusScore ?? '-' }}</strong>
              </span>
              <span>
                <small>个人评分</small>
                <strong>{{ roundEntryInspectFeedback ? `${roundEntryInspectFeedback.personalSubmitted || 0} / ${roundEntryInspectFeedback.personalTotal || 0}` : '-' }}</strong>
              </span>
              <span v-if="isRoundScoreDetailRanking">
                <small>{{ roundEntryInspectContext?.awardGroupName ? `${roundEntryInspectContext.awardGroupName} · 名次` : '本轮结果' }}</small>
                <strong :class="{ award: roundEntryInspectContext?.awardLabel }">
                  {{ roundEntryInspectContext?.awardLabel || '未入选' }}
                </strong>
              </span>
              <span v-else-if="!isFeedbackOnlyCompetition">
                <small>晋级</small>
                <strong :class="{ advanced: roundEntryInspectContext?.advanced }">
                  {{ roundEntryInspectContext?.advanced ? '已晋级' : '未晋级' }}
                </strong>
              </span>
            </div>
          </section>

          <section class="round-entry-inspect-card">
            <header><h3>基本信息</h3></header>
            <dl class="round-entry-inspect-dl">
              <div><dt>酒款名称</dt><dd>{{ roundEntryInspectDetail?.name || roundEntryInspectContext?.name || '-' }}</dd></div>
              <div><dt>短编号</dt><dd>{{ roundEntryInspectDetail?.shortCode || roundEntryInspectContext?.shortCode || '-' }}</dd></div>
              <div><dt>厂牌</dt><dd>{{ roundEntryInspectDetail?.breweryCompanyName || '-' }}</dd></div>
              <div><dt>投递组别</dt><dd>{{ roundEntryInspectDetail?.categoryName || roundEntryInspectContext?.categoryName || '-' }}</dd></div>
              <div><dt>基础风格</dt><dd>{{ roundEntryInspectDetail?.style || roundEntryInspectContext?.style || '-' }}</dd></div>
              <div><dt>酒精度</dt><dd>{{ roundEntryInspectDetail?.abv == null ? '-' : `${roundEntryInspectDetail.abv}%` }}</dd></div>
              <div><dt>箱号</dt><dd>{{ roundEntryInspectDetail?.boxNumber || '-' }}</dd></div>
              <div><dt>报名时间</dt><dd>{{ formatDateTime(roundEntryInspectDetail?.submittedAt) }}</dd></div>
              <div><dt>样品状态</dt><dd>{{ roundEntryInspectDetail ? (roundEntryInspectDetail.stored ? '已入库' : '未入库') : '-' }}</dd></div>
            </dl>
          </section>

          <section v-if="roundEntryInspectDetail?.extraFields?.length" class="round-entry-inspect-card">
            <header><h3>报名补充信息</h3></header>
            <dl class="round-entry-inspect-dl">
              <div v-for="field in roundEntryInspectDetail.extraFields" :key="field.key || field.label">
                <dt>{{ field.label || field.key }}</dt>
                <dd>{{ field.value || '-' }}</dd>
              </div>
            </dl>
          </section>
        </aside>

        <section class="round-entry-inspect-main">
          <template v-if="roundEntryInspectFeedback">
            <section class="feedback-block">
              <div class="feedback-block-title">
                <h2>桌长最终意见</h2>
                <span>{{ [roundEntryInspectFeedback.roundName, roundEntryInspectFeedback.tableName].filter(Boolean).join(' · ') }}</span>
              </div>
              <article v-if="roundEntryInspectFeedback.captainOpinion?.submitted" class="captain-opinion-card">
                <div class="captain-opinion-meta">
                  <span>桌长 <strong>{{ roundEntryInspectFeedback.captainOpinion.captainName || '未知桌长' }}</strong></span>
                  <span>共识分 <strong class="score-highlight">{{ roundEntryInspectFeedback.captainOpinion.consensusScore }}</strong> / {{ roundEntryInspectFeedback.captainOpinion.maxConsensus || 50 }}</span>
                  <em v-if="!isFeedbackOnlyCompetition" :class="{ advanced: roundEntryInspectFeedback.captainOpinion.advanced }">{{ roundEntryInspectFeedback.captainOpinion.advanced ? '已晋级' : '未晋级' }}</em>
                  <small>提交于 {{ formatFeedbackTime(roundEntryInspectFeedback.captainOpinion.submittedAt) }}</small>
                  <small>评语 {{ formatCommentCount(roundEntryInspectFeedback.captainOpinion.commentCharCount) }}</small>
                </div>
                <p>{{ roundEntryInspectFeedback.captainOpinion.comments || '暂无综合评语' }}</p>
              </article>
              <article v-else class="captain-missing-card">
                <Warning />
                <span>桌长尚未提交最终意见</span>
              </article>
            </section>

            <section class="feedback-block">
              <div class="feedback-block-title">
                <h2>评审原始评分与评语</h2>
                <span>{{ roundEntryInspectFeedback.personalSubmitted || 0 }} / {{ roundEntryInspectFeedback.personalTotal || 0 }} 已提交</span>
              </div>
              <div class="judge-score-list">
                <article
                  v-for="judge in roundEntryInspectFeedback.judges"
                  :key="`${roundEntryInspectFeedback.beerUuid}-${judge.judgePublicId || judge.judgeName}-${judge.role}`"
                  :class="['judge-score-card', { missing: !judge.scored }]"
                >
                  <header>
                    <span>
                      <strong>{{ judge.judgeName }}</strong>
                      <small :class="{ captain: judge.role === 'CAPTAIN' }">{{ judge.roleLabel || feedbackRoleLabel(judge.role) }}</small>
                      <em v-if="feedbackJudgeAnomalyLabel(judge.anomaly)" :class="['judge-anomaly', judge.anomaly]">{{ feedbackJudgeAnomalyLabel(judge.anomaly) }}</em>
                    </span>
                    <span v-if="judge.scored" class="judge-score-meta">
                      <small>提交于 {{ formatFeedbackTime(judge.submittedAt) }}</small>
                      <small v-if="judge.durationSeconds">用时 {{ formatJudgeDuration(judge.durationSeconds) }}</small>
                      <small>评语 {{ formatCommentCount(judge.commentCharCount) }}</small>
                      <strong>总分 {{ judge.totalScore }} / {{ judge.maxTotal || 50 }}</strong>
                    </span>
                  </header>
                  <p v-if="!judge.scored" class="judge-missing-text">该评审尚未提交个人评分</p>
                  <div v-else class="judge-dimension-list">
                    <div v-for="dimension in judge.dimensions" :key="dimension.key || dimension.label" class="judge-dimension-row">
                      <span>{{ dimension.label || dimension.key }}</span>
                      <div v-if="isDimensionCheckbox(dimension)" class="feedback-check-value">
                        <strong v-if="isDimensionScored(dimension)">{{ dimension.score }} / {{ dimension.maxScore }}</strong>
                        <div class="feedback-option-tags">
                          <span v-for="option in dimension.selectedOptions || []" :key="option">{{ option }}</span>
                          <span v-if="!(dimension.selectedOptions || []).length" class="empty">未选择</span>
                        </div>
                      </div>
                      <strong v-else>{{ feedbackDimensionValue(dimension) }}</strong>
                      <p v-if="isDimensionScored(dimension) || isDimensionCheckbox(dimension)">{{ dimension.note }}</p>
                    </div>
                  </div>
                </article>
              </div>
            </section>

            <section v-if="roundEntryInspectIssues.length" class="feedback-block">
              <h2 class="feedback-issue-title">复核提示</h2>
              <ul class="feedback-issue-list">
                <li v-for="issue in roundEntryInspectIssues" :key="issue.message" :class="issue.severity">
                  <Warning />
                  <span>{{ issue.message }}</span>
                </li>
              </ul>
            </section>
          </template>
          <div v-else class="round-entry-inspect-empty">
            暂无该酒款的评审意见，评分提交后可在评语复核中查看。
          </div>
        </section>
      </div>
    </el-dialog>

    <el-dialog
      v-model="feedbackEditor.visible"
      :close-on-click-modal="false"
      class="feedback-editor-dialog"
      width="760px"
      destroy-on-close
    >
      <template #header>
        <div class="feedback-editor-title">
          <strong>{{ feedbackEditorTitle }}</strong>
          <small>{{ feedbackEditorSubtitle }}</small>
        </div>
      </template>

      <div class="feedback-editor">
        <div class="feedback-editor-context">
          <span>{{ feedbackEditor.entryTitle || '-' }}</span>
          <span>{{ feedbackEditor.entryMeta || '-' }}</span>
          <span v-if="feedbackEditor.targetLabel">{{ feedbackEditor.targetLabel }}</span>
        </div>

        <label v-if="feedbackEditor.type === 'captain'" class="feedback-editor-field">
          <span>综合评语</span>
          <textarea v-model="feedbackEditor.comments" rows="8" maxlength="1000" />
        </label>

        <div v-else class="feedback-editor-dimensions">
          <article v-for="dimension in feedbackEditor.dimensions" :key="dimension.key || dimension.label" class="feedback-editor-dimension">
            <div>
              <strong>{{ dimension.label || dimension.key }}</strong>
              <small>{{ feedbackEditorDimensionValue(dimension) }}</small>
            </div>
            <textarea v-model="dimension.note" rows="3" maxlength="500" />
          </article>
        </div>

        <label class="feedback-editor-field">
          <span>修改原因</span>
          <input v-model.trim="feedbackEditor.reason" maxlength="120" />
        </label>

        <div class="feedback-editor-footer">
          <span :class="{ warning: feedbackEditorEffectiveLength === 0 }">有效字数 {{ feedbackEditorEffectiveLength }}</span>
          <div>
            <button class="tool-button" type="button" :disabled="feedbackEditor.saving" @click="closeFeedbackCommentEditor">取消</button>
            <button class="tool-button primary" type="button" :disabled="!canSubmitFeedbackEditor" @click="submitFeedbackCommentEdit">
              {{ feedbackEditor.saving ? '保存中' : '保存' }}
            </button>
          </div>
        </div>
      </div>
    </el-dialog>

    <el-dialog
      v-model="collectionQrPreviewOpen"
      title="收款码"
      width="min(520px, 92vw)"
      append-to-body
      destroy-on-close
    >
      <img v-if="collectionQrPreviewUrl" :src="collectionQrPreviewUrl" alt="收款码" class="collection-qr-zoom" />
    </el-dialog>

    <ImageCropDialog
      v-model="qrCropOpen"
      :file="qrCropFile"
      title="调整收款码"
      output-suffix="qr"
      @confirm="applyCollectionQrCrop"
    />

    <datalist id="competition-box-number-options">
      <option v-for="boxNumber in entryBoxNumberOptions" :key="boxNumber" :value="boxNumber" />
    </datalist>

    <div v-if="feedbackEntryDetailOpen" class="feedback-entry-detail-mask" @click.self="closeFeedbackEntryDetail">
      <aside class="feedback-entry-detail-drawer" role="dialog" aria-modal="true" aria-labelledby="feedback-entry-detail-title">
        <header class="feedback-entry-detail-drawer-head">
          <div>
            <span>酒款详情</span>
            <h2 id="feedback-entry-detail-title">{{ feedbackEntryDetail?.name || selectedFeedbackEntry?.entryName || '未命名酒款' }}</h2>
            <small>{{ feedbackEntryDetail?.shortCode || selectedFeedbackEntry?.shortCode || feedbackEntryDetail?.uuid || selectedFeedbackEntry?.beerUuid || '-' }}</small>
          </div>
          <button type="button" title="关闭详情" @click="closeFeedbackEntryDetail"><Close /></button>
        </header>

        <section v-if="feedbackEntryDetailLoading" class="feedback-entry-detail-loading">正在加载酒款详情</section>
        <div v-else-if="feedbackEntryDetail" class="feedback-entry-detail-content">
          <section class="feedback-entry-detail-section">
            <h3>基本信息</h3>
            <dl class="feedback-entry-detail-grid">
              <div><dt>酒款名称</dt><dd>{{ feedbackEntryDetail.name || '-' }}</dd></div>
              <div><dt>短编号</dt><dd>{{ feedbackEntryDetail.shortCode || '-' }}</dd></div>
              <div><dt>厂牌</dt><dd>{{ feedbackEntryDetail.breweryCompanyName || '-' }}</dd></div>
              <div><dt>投递组别</dt><dd>{{ feedbackEntryDetail.categoryName || selectedFeedbackEntry?.categoryName || '-' }}</dd></div>
              <div><dt>基础风格</dt><dd>{{ feedbackEntryDetail.style || selectedFeedbackEntry?.style || '-' }}</dd></div>
              <div><dt>酒精度</dt><dd>{{ feedbackEntryDetail.abv == null ? '-' : `${feedbackEntryDetail.abv}%` }}</dd></div>
            </dl>
          </section>

          <section v-if="feedbackEntryDetail.extraFields?.length" class="feedback-entry-detail-section">
            <h3>报名补充信息</h3>
            <dl class="feedback-entry-detail-grid">
              <div v-for="field in feedbackEntryDetail.extraFields" :key="field.key || field.label">
                <dt>{{ field.label || field.key }}</dt>
                <dd>{{ field.value || '-' }}</dd>
              </div>
            </dl>
          </section>

        </div>
        <div v-else class="feedback-entry-detail-loading">暂无酒款详情</div>
      </aside>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import AdminPageHeader from '@/components/admin/AdminPageHeader.vue'
import ImageCropDialog from '@/components/admin/ImageCropDialog.vue'
import {
  Back,
  Calendar,
  Check,
  CircleCheck,
  Clock,
  Close,
  DataAnalysis,
  Delete,
  Download,
  EditPen,
  Files,
  Finished,
  Lock,
  Medal,
  Plus,
  Refresh,
  Right,
  Search,
  Setting,
  Tickets,
  TrendCharts,
  Warning,
} from '@element-plus/icons-vue'
import { exportCategoryStyleScope } from './competitionCategoryExport'
import CompetitionPromotionFields from './components/CompetitionPromotionFields.vue'
import { promotionIssue, promotionPayload } from './competitionPromotions'
import { earlyBirdTierPrice, feeTierDisplayIssue, feeTierIssue, tierPriceToZhe } from './competitionFeeTiers'
import {
  defaultScoreConfigs,
  fieldTypeLabels,
  formatDate,
  formatDateTime,
  getScoreTotal,
  roleLabels,
  statusMeta,
} from './competitionStore'
import {
  addRoundTableEntry,
  closeCompetitionRegistration,
  completeFirstRound,
  confirmCompetitionAwards,
  createFirstRound,
  createNextRound,
  deleteAwardCertificate,
  deleteDraftRound,
  changeRoundTableJudgeMembers,
  deleteCompetition,
  downloadAwardCertificate,
  exportCompetitionScoringData,
  exportScoreConfigs,
  fetchAdminEntries,
  fetchCompetitionAnalytics,
  fetchCompetitionAwardRules,
  fetchCompetitionAwards,
  fetchCompetitionEntryPool,
  fetchCompetitionFeedbackReview,
  fetchCompetitionFeedbackReviewPage,
  fetchAdminEntryDetail,
  fetchAwardCertificateTicket,
  fetchCompetitionCollection,
  fetchCompetitionCollectionQr,
  fetchCompetitionDetail,
  fetchCompetitionOverview,
  fetchCompetitionProgress,
  fetchCompetitionResultDrafts,
  fetchCompetitionSponsors,
  fetchJudges,
  fetchEnabledStyleLibraries,
  generateCompetitionAwards,
  lockRound,
  markEntryStored,
  openCompetitionRegistration,
  overrideRoundTableConfirmation,
  prepareCompetitionJudging,
  publishCompetitionResults,
  publishRound,
  reopenCompetitionRegistration,
  removeRoundTableEntry,
  returnCompetitionToSampleCheck,
  saveRoundAllocation,
  updateCompetitionFeedbackComment,
  updateCompetitionBaseInfo,
  updateCompetitionRefundPolicy,
  updateCompetitionCategories,
  updateCompetitionCategoryStyleScopes,
  updateCompetitionCollection,
  updateCompetitionEntryFields,
  updateCompetitionJudgeAssignments,
  updateCompetitionJudgeTables,
  updateCompetitionSponsors,
  updateCompetitionStyles,
  updateScoreConfigs,
  uploadAwardCertificate,
  uploadCompetitionCollectionQr,
  uploadCompetitionSponsorLogo,
} from '@/api/admin'
import { fetchBeerCoinOverview } from '@/api/beerCoin'
import { ADMIN_TYPES } from '@/config/adminAccess'
import { getAdminType } from '@/utils/auth'
import { brewTypeOptions } from '@/utils/competitionMeta'
import { fallbackStyleLibraries, getStyleLibrary, normalizeStyleLibraries } from './styleLibraries'
import CreateRoundWizard from './components/competition-detail/CreateRoundWizard.vue'
import CompetitionAnalyticsPanel from './components/competition-detail/CompetitionAnalyticsPanel.vue'
import JudgePerformancePanel from './components/competition-detail/JudgePerformancePanel.vue'
import TableAllocationWorkbench from './components/competition-detail/TableAllocationWorkbench.vue'
import { createSerialTaskQueue, drainDirtyTask, matchesCompetitionRequest } from './competitionDraftCoordinator'

const route = useRoute()
const router = useRouter()
const detailTabKeys = new Set(['overview', 'analysis', 'baseInfo', 'sponsors', 'entryConfig', 'entries', 'judges', 'rounds', 'score', 'feedback', 'performance', 'results'])
const roundProgressPollIntervalMs = 8000
const activeTab = ref(normalizeDetailTab(route.query.tab))
const loading = ref(false)
const competition = ref(null)
const beerCoinOverview = ref(null)
const beerCoinWalletLoading = ref(false)
const beerCoinWalletFailed = ref(false)
const loadedSectionCompetitionIds = reactive({
  sponsors: '',
  styleLibraries: '',
  judges: '',
  entryPool: '',
  rounds: '',
  results: '',
})
const competitionAnalytics = ref(null)
const competitionAnalyticsLoading = ref(false)
const competitionAnalyticsCompetitionId = ref(null)
let roundProgressPollTimer = null
let detailRequestGeneration = 0
let roundProgressRequestGeneration = 0
let roundTableNameAutoSaveTimer = null
let allocationSavePendingCount = 0
const allocationSaveCoordinator = createSerialTaskQueue((pendingCount) => {
  allocationSavePendingCount = pendingCount
  allocationDraftSaving.value = pendingCount > 0
})
const allocationDraftDirtyVersions = new Map()
const categoryForm = reactive([])
const SCOPE_SEARCH_KEY = '__search__'
const baseForm = reactive({
  name: '',
  code: '',
  competitionDate: '',
  brewType: 'COMMERCIAL',
  registrationStart: '',
  registrationDeadline: '',
  entryFee: 0,
  earlyBirdEnabled: false,
  earlyBirdFee: '',
  earlyBirdDeadline: '',
  tierPricingEnabled: false,
  firstEntryFree: false,
  buyGiftEnabled: false,
  buyQuantity: '',
  giftQuantity: '',
  feeTiers: [{ startQuantity: 3, price: '' }],
  refundApprovalMode: 'AUTO_APPROVE',
  description: '',
  rulesUrl: '',
  deliveryMethod: 'BOTH',
  sampleArrivalStart: '',
  sampleArrivalDeadline: '',
  sampleQuantityNote: '',
  deliveryRecipient: '',
  deliveryPhone: '',
  deliveryAddress: '',
  deliveryNote: '',
  logisticsVisibility: 'PAYMENT_CONFIRMED',
})
const baseFormBaseline = ref('')
const refundPolicySaving = ref(false)
const sponsorForm = reactive([])
const sponsorLogoInputRefs = new Map()
const sponsorLogoCropOutputWidth = 720
const sponsorLogoCropOutputHeight = 720
const sponsorLogoCrop = reactive({
  open: false,
  sponsor: null,
  file: null,
  previewUrl: '',
  imageWidth: 0,
  imageHeight: 0,
  scale: 1,
  x: 0,
  y: 0,
  dragging: false,
  dragStartX: 0,
  dragStartY: 0,
  startX: 0,
  startY: 0,
  uploading: false,
})
const entryFieldForm = reactive([])
const judgeTableForm = reactive([])
const judgeAssignmentForm = reactive([])
const scoreConfigForm = reactive([])
const selectedScoreScopeId = ref(0)
const newScoreScopeCategoryId = ref(null)
const exportingScoreConfigs = ref(false)
const SCORE_ROLE_ORDER = ['CROSS', 'PROFESSIONAL', 'CAPTAIN']
const FLEXIBLE_DIMENSION_MIN = 2
const FLEXIBLE_DIMENSION_MAX = 8
const judgePool = ref([])
let judgePoolSearchToken = 0
let judgePoolSearchTimer = null
const feedbackReviewEntries = ref([])
const feedbackReviewLoading = ref(false)
const feedbackReviewCompetitionId = ref(null)
const feedbackServerTotal = ref(0)
const feedbackServerMode = ref(true)
const feedbackFilterOptions = reactive({ tableNames: [], categoryNames: [] })
const selectedFeedbackEntryKey = ref('')
const feedbackEntryDetailOpen = ref(false)
const feedbackEntryDetailLoading = ref(false)
const feedbackEntryDetail = ref(null)
const feedbackFilters = reactive({
  keyword: '',
  tableName: '全部',
  categoryName: '全部',
  judgeType: '全部',
  status: 'all',
  advanced: 'all',
})
const feedbackPagination = reactive({ page: 1, pageSize: 20 })
const entryPagination = reactive({ page: 1, pageSize: 20 })
const entryFilters = reactive({
  keyword: '',
  deliveryStatus: '',
  paymentStatus: '',
  categoryId: '',
})
const feedbackEditor = reactive({
  visible: false,
  saving: false,
  type: '',
  scoreRecordId: null,
  expectedUpdatedAt: '',
  entryTitle: '',
  entryMeta: '',
  targetLabel: '',
  comments: '',
  reason: '',
  dimensions: [],
})
const judgeKeyword = ref('')
const judgeRoleFilter = ref('UNASSIGNED')
const allocationMode = ref('judges')
const allocationDraftSaving = ref(false)
const selectedTableLocalId = ref(null)
const selectedRole = ref('CAPTAIN')
const draggingItem = ref(null)
const draggingJudgePublicId = computed(() => (draggingItem.value?.type === 'judge' ? draggingItem.value.judgePublicId : ''))
const awardCertificateInput = ref(null)
const certificateTargetAward = ref(null)
const certificateActionIds = ref(new Set())
const pathAuditOpen = ref(false)
const publishRegistrationConfirmOpen = ref(false)
const publishRegistrationLoading = ref(false)
const closeRegistrationConfirmOpen = ref(false)
const closeRegistrationLoading = ref(false)
const roundPublishConfirmOpen = ref(false)
const roundPublishLoading = ref(false)
const roundPublishBlockedDialogOpen = ref(false)
const roundPublishBlockedMessage = ref('')
const roundLockConfirmOpen = ref(false)
const roundLockLoading = ref(false)
const roundLockTargetRoundId = ref('')
const firstRoundCompleteConfirmOpen = ref(false)
const firstRoundCompleteLoading = ref(false)
const businessConfirm = reactive({
  open: false,
  loading: false,
  action: '',
  kicker: '',
  title: '',
  copy: '',
  summary: [],
  confirmText: '确认',
  cancelText: '取消',
  loadingText: '处理中',
  tone: 'warning',
  reasonLabel: '',
  reasonPlaceholder: '',
  reason: '',
  reasonMaxLength: 255,
  boxNumberLabel: '',
  boxNumberPlaceholder: '输入或选择箱号',
  boxNumber: '',
  deadlineLabel: '',
  deadlineValue: '',
  deadlineRequired: false,
  payload: null,
})
const businessConfirmReasonInvalid = computed(() => Boolean(businessConfirm.reasonLabel && !businessConfirm.reason.trim()))
const businessConfirmDeadlineInvalid = computed(() => Boolean(businessConfirm.deadlineRequired && !businessConfirm.deadlineValue))

const rounds = ref([])
const roundEntryPool = ref([])
const entryPageRecords = ref([])
const entryPageTotal = ref(0)
const firstRoundDraft = reactive({
  id: 'first-round-draft',
  roundNo: 1,
  name: '首轮草稿',
  type: 'SCORE',
  status: 'DRAFT',
  tables: [],
  isPreparationDraft: true,
})
const activeRoundId = ref('')
const selectedRoundTableId = ref('')
const roundProgressSection = ref(null)
const roundScoreDetailDialogOpen = ref(false)
const roundScoreDetailTableId = ref('')
const roundEntryInspectOpen = ref(false)
const roundEntryInspectLoading = ref(false)
const roundEntryInspectContext = ref(null)
const roundEntryInspectDetail = ref(null)
const roundEntryInspectFeedback = ref(null)
const roundEntryInspectFeedbackCache = ref(null)
const roundEntryInspectFeedbackCompetitionId = ref('')
const roundEntryInspectFeedbackLoadedAt = ref(0)
const pendingFeedbackEntryKey = ref('')
let roundEntryInspectRequestToken = 0
const roundKeyword = ref('')
const roundCategoryFilter = ref('全部')
const selectedEntryUuids = ref([])
const createRoundDialogOpen = ref(false)
const createRoundForm = reactive({
  targetMode: 'MEDALS',
  targetCount: 3,
  tableCount: 1,
})
const entryAutoAssignDialogOpen = ref(false)
const entryAutoAssignTableId = ref('')
const entryAutoAssignForm = reactive({
  mode: 'quick',
  categoryId: null,
  quantity: 1,
  codes: '',
  boxNumber: '',
})
const selectedStyleLibraryVersion = ref('')
const styleLibraryOptions = ref(normalizeStyleLibraries(fallbackStyleLibraries))
const styleDistributionListRef = ref(null)
const styleDistributionHasOverflow = ref(false)
let styleDistributionResizeObserver = null

const tabs = [
  { key: 'overview', label: '概览', icon: DataAnalysis },
  { key: 'analysis', label: '数据分析', icon: TrendCharts },
  { key: 'baseInfo', label: '基础信息', icon: Setting },
  { key: 'sponsors', label: '赞助商', icon: Medal },
  { key: 'entryConfig', label: '报名配置', icon: Setting },
  { key: 'score', label: '评分表', icon: Finished },
  { key: 'entries', label: '参赛酒款', icon: Tickets },
  { key: 'judges', label: '分桌分配', icon: Files },
  { key: 'rounds', label: '轮次编排', icon: Calendar },
  { key: 'feedback', label: '评价查看', icon: CircleCheck },
  { key: 'performance', label: '评审表现', icon: Medal },
  { key: 'results', label: '结果发布', icon: Medal },
]

const detailTabs = computed(() => tabs
  .map((tab) => {
    const disabledReason = resolveDetailTabDisabledReason(tab.key)
    return {
      ...tab,
      label: tab.key === 'results' && isFeedbackOnlyCompetition.value ? '诊断发布' : tab.label,
      enabled: !disabledReason,
      disabledReason,
    }
  }))

const entryStatusLabels = {
  PENDING_PAYMENT: '待支付',
  REGISTERED: '已报名',
  STORED: '已入库',
  CANCELED: '已取消',
  RESULT_PUBLISHED: '结果已出',
}

const roleOptions = [
  { label: '桌长', value: 'CAPTAIN' },
  { label: '专业评审', value: 'PROFESSIONAL' },
  { label: '跨界评审', value: 'CROSS' },
]

const roleFilters = [
  { label: '未分配', value: 'UNASSIGNED' },
  { label: '全部', value: 'ALL' },
]

const roundStatusLabels = {
  DRAFT: '草稿',
  PUBLISHED: '已发布',
  IN_PROGRESS: '处理中',
  SUBMITTED: '已提交',
  LOCKED: '已锁定',
}

const statusInfo = computed(() => statusMeta[competition.value?.status] || statusMeta.DRAFT)
const adminType = computed(() => getAdminType())
const isOrganizerAdmin = computed(() => adminType.value === ADMIN_TYPES.ORGANIZER_ADMIN || adminType.value === ADMIN_TYPES.ORGANIZER_SUB_ADMIN)
const beerCoinSettlement = computed(() => competition.value?.beerCoinSettlement || {})
const beerCoinApplicable = computed(() => (
  isOrganizerAdmin.value && beerCoinSettlement.value.applicable === true
))
const beerCoinWallet = computed(() => beerCoinOverview.value?.wallet || null)
const beerCoinRequiredQuantity = computed(() => (
  competition.value?.status === 'DRAFT'
    ? Math.max(Number(beerCoinSettlement.value.requiredQuantity || 1), 1)
    : Math.max(Number(beerCoinSettlement.value.pendingQuantity || 0), 0)
))
const beerCoinWalletInsufficient = computed(() => (
  beerCoinApplicable.value
  && beerCoinWallet.value
  && Number(beerCoinWallet.value.availableQuantity || 0) < beerCoinRequiredQuantity.value
))
const beerCoinBalanceUnknown = computed(() => (
  beerCoinApplicable.value && beerCoinWalletFailed.value && !beerCoinWallet.value
))
const beerCoinWalletBalanceText = computed(() => {
  if (beerCoinWalletLoading.value) return '读取中'
  if (beerCoinWallet.value) return `${formatInteger(beerCoinWallet.value.availableQuantity)} 枚`
  return '读取失败'
})
const beerCoinBlockReason = computed(() => {
  if (!beerCoinApplicable.value) return ''
  if (beerCoinBalanceUnknown.value) return '啤酒币余额读取失败，请刷新页面后重试'
  if (beerCoinWalletInsufficient.value) {
    const available = Number(beerCoinWallet.value?.availableQuantity || 0)
    return `啤酒币不足：还需 ${formatInteger(Math.max(beerCoinRequiredQuantity.value - available, 0))} 枚，当前 ${formatInteger(available)} 枚，请在「啤酒币」页面购买后继续`
  }
  return ''
})
const editable = computed(() => competition.value?.editableScopes || {})
const scoreScopeCategoryIds = computed(() => {
  const ids = new Set([0])
  scoreConfigForm.forEach((config) => ids.add(Number(config.categoryId || 0)))
  return [...ids].sort((left, right) => left - right)
})
const scoreScopes = computed(() => scoreScopeCategoryIds.value.map((categoryId) => {
  const configs = scoreConfigsForScope(categoryId)
  const ready = configs.length === 3 && !validateScoreScope(categoryId)
  return {
    categoryId,
    label: scoreScopeLabel(categoryId),
    ready,
    summary: ready ? '50 分' : '待配置',
  }
}))
const currentScoreConfigs = computed(() => sortScoreConfigs(scoreConfigsForScope(selectedScoreScopeId.value)))
const addableScoreCategories = computed(() => {
  const existing = new Set(scoreConfigForm.map((config) => Number(config.categoryId || 0)))
  return (competition.value?.categories || []).filter((category) => !existing.has(Number(category.id)))
})
const isTenantCompetition = computed(() => competition.value?.organizerType === 'TENANT')
const collectionConfig = ref(null)
const collectionSaving = ref(false)
const collectionBaseline = ref('')
const collectionQrInput = ref(null)
const collectionQrLocalUrl = ref('')
const collectionQrRemoteUrl = ref('')
const collectionQrPreviewOpen = ref(false)
const qrCropOpen = ref(false)
const qrCropFile = ref(null)
const qrCropSourceFile = ref(null)
const collectionForm = reactive({
  methodMode: 'BOTH',
  qrFile: null,
  bankAccountName: '',
  bankAccountNo: '',
  bankName: '',
  collectionNote: '',
  paymentContact: '',
  skipPaymentConfirm: false,
  paymentRemarkRequired: false,
})
const collectionMethodOptions = [
  { label: '收款码', value: 'WECHAT' },
  { label: '银行转账', value: 'BANK' },
  { label: '收款码+银行转账', value: 'BOTH' },
]
const collectionEditable = computed(() => Boolean(editable.value.collection))
const collectionWechatEnabled = computed(() => ['WECHAT', 'BOTH'].includes(collectionForm.methodMode))
const collectionBankEnabled = computed(() => ['BANK', 'BOTH'].includes(collectionForm.methodMode))
const collectionEnabledMethods = computed(() => [
  ...(collectionWechatEnabled.value ? ['WECHAT_QR'] : []),
  ...(collectionBankEnabled.value ? ['BANK_TRANSFER'] : []),
])
const collectionQrAssetId = computed(() => collectionConfig.value?.wechatQrAssetId || null)
const collectionQrPreviewUrl = computed(() => collectionQrLocalUrl.value || collectionQrRemoteUrl.value)
const collectionQrStatusText = computed(() => (collectionQrAssetId.value ? '已上传收款码' : '尚未上传收款码'))
const collectionDirty = computed(() => (
  Boolean(collectionForm.qrFile) || collectionBaseline.value !== serializeCollectionForm()
))
collectionBaseline.value = serializeCollectionForm()
const refundPolicyDirty = computed(() => (
  baseForm.refundApprovalMode !== (competition.value?.refundApprovalMode || 'AUTO_APPROVE')
))
// 退款审批方式由独立的「保存退款设置」负责，不计入基础信息的未保存更改
const baseInfoDirty = computed(() => baseFormBaseline.value !== serializeBaseForm())
const refundPolicyTooltip = computed(() => {
  const deadline = competition.value?.refundPolicyEditableUntil
  const cutoff = deadline ? formatDateTime(deadline) : '报名截止时间'
  return competition.value?.refundPolicyEditable
    ? `${cutoff}前可调整；修改后仅影响新提交的退款申请。银行转账退款仍需确认实际退款完成。`
    : `退款申请已于${cutoff}截止，审批方式不能再修改。`
})
const hasDataIssues = computed(() => Boolean(competition.value?.dataIntegrityIssues?.length))
const registrationRequiredKeys = ['baseInfo', 'categories', 'styleLibrary']
const registrationRequiredChecks = computed(() => (competition.value?.checks || []).filter((check) => registrationRequiredKeys.includes(check.key)))
const registrationReadyCount = computed(() => registrationRequiredChecks.value.filter((check) => check.state === 'done').length)
const selectedStyleLibrary = computed(() => getStyleLibrary(selectedStyleLibraryVersion.value || competition.value?.styleLibraryVersion, styleLibraryOptions.value))
const styleSnapshot = computed(() => competition.value?.styles || [])
const selectedStyleItems = computed(() => {
  const libraryItems = selectedStyleLibrary.value?.styleItems || []
  const items = libraryItems.length ? libraryItems : styleSnapshot.value
  return items.filter((style) => style.status !== 0)
})
const styleCategorySummary = computed(() => {
  const counts = new Map()
  selectedStyleItems.value.forEach((style) => {
    const name = style.categoryName || '未归类'
    counts.set(name, (counts.get(name) || 0) + 1)
  })
  return [...counts.entries()].map(([name, count]) => ({ name, count }))
})
const allStyleNames = computed(() => selectedStyleItems.value.map((style) => style.name).filter(Boolean))
const allStyleNameSet = computed(() => new Set(allStyleNames.value))
const styleCategoryGroups = computed(() => {
  const groups = []
  const byName = new Map()
  selectedStyleItems.value.forEach((style) => {
    const categoryName = style.categoryName || '未归类'
    let group = byName.get(categoryName)
    if (!group) {
      group = { name: categoryName, styles: [] }
      byName.set(categoryName, group)
      groups.push(group)
    }
    group.styles.push(style)
  })
  return groups
})
const styleCategoryByName = computed(() => new Map(styleCategoryGroups.value.map((group) => [group.name, group])))

function createCategoryItem(name = '', styleNames = null) {
  return {
    localId: `category-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    name,
    styleNames: Array.isArray(styleNames) && styleNames.length ? [...styleNames] : null,
    expanded: false,
    search: '',
    activeCategory: '',
  }
}

function isCategoryRestricted(item) {
  return Array.isArray(item.styleNames)
}

function selectedStyleCount(item) {
  if (!isCategoryRestricted(item)) return allStyleNames.value.length
  return item.styleNames.filter((name) => allStyleNameSet.value.has(name)).length
}

function categoryScopeSummary(item) {
  if (!isCategoryRestricted(item)) return `不限风格（${allStyleNames.value.length} 个可选）`
  const count = selectedStyleCount(item)
  if (!count) return '未选风格'
  const groupCount = styleCategoryGroups.value
    .filter((group) => group.styles.some((style) => item.styleNames.includes(style.name)))
    .length
  return `限 ${groupCount} 类 · ${count} 个风格`
}

function categoryScopeNames(item) {
  if (!isCategoryRestricted(item)) return ''
  const names = styleCategoryGroups.value
    .filter((group) => group.styles.some((style) => item.styleNames.includes(style.name)))
    .map((group) => group.name)
  if (!names.length) return ''
  return names.length > 4 ? `${names.slice(0, 4).join('、')} +${names.length - 4} 类` : names.join('、')
}

function unmatchedStyleNames(item) {
  if (!isCategoryRestricted(item)) return []
  return item.styleNames.filter((name) => !allStyleNameSet.value.has(name))
}

function removeUnmatchedStyles(item) {
  item.styleNames = item.styleNames.filter((name) => allStyleNameSet.value.has(name))
}

function ensureActiveCategory(item) {
  if (item.activeCategory && (item.activeCategory === SCOPE_SEARCH_KEY || styleCategoryByName.value.has(item.activeCategory))) {
    return
  }
  const selectedGroup = styleCategoryGroups.value
    .find((group) => group.styles.some((style) => item.styleNames?.includes(style.name)))
  item.activeCategory = selectedGroup?.name || styleCategoryGroups.value[0]?.name || ''
}

function toggleCategoryScope(item) {
  item.expanded = !item.expanded
  if (item.expanded) ensureActiveCategory(item)
}

function toggleCategoryRestriction(item, restricted) {
  item.styleNames = restricted ? [] : null
  item.expanded = true
  if (restricted) ensureActiveCategory(item)
}

function setCategoryScopeAll(item) {
  item.styleNames = null
}

function clearCategoryScope(item) {
  item.styleNames = []
}

function matchesScopeQuery(style, query) {
  if (!query) return true
  return [style.name, style.styleCode, style.categoryName]
    .filter(Boolean)
    .some((value) => String(value).toLowerCase().includes(query))
}

function categoryStyleState(item, group) {
  const selected = new Set(item.styleNames || [])
  const count = group.styles.filter((style) => selected.has(style.name)).length
  return {
    count,
    total: group.styles.length,
    checked: count > 0 && count === group.styles.length,
    indeterminate: count > 0 && count < group.styles.length,
  }
}

function toggleCategoryStyles(item, group, checked) {
  if (!isCategoryRestricted(item)) item.styleNames = []
  const selected = new Set(item.styleNames)
  group.styles.forEach((style) => {
    if (checked) selected.add(style.name)
    else selected.delete(style.name)
  })
  item.styleNames = [...selected]
}

function isStyleSelected(item, styleName) {
  return isCategoryRestricted(item) && item.styleNames.includes(styleName)
}

function toggleStyleSelection(item, style, checked) {
  if (!isCategoryRestricted(item)) item.styleNames = []
  const selected = new Set(item.styleNames)
  if (checked) selected.add(style.name)
  else selected.delete(style.name)
  item.styleNames = [...selected]
}

function visibleScopeCategories(item) {
  const query = item.search.toLowerCase()
  if (!query) {
    const selected = []
    const rest = []
    styleCategoryGroups.value.forEach((group) => {
      (group.styles.some((style) => isStyleSelected(item, style.name)) ? selected : rest).push(group)
    })
    return [...selected, ...rest]
  }
  return styleCategoryGroups.value.filter((group) => (
    group.name.toLowerCase().includes(query) || group.styles.some((style) => matchesScopeQuery(style, query))
  ))
}

function searchResultStyles(item) {
  const query = item.search.toLowerCase()
  if (!query) return []
  return selectedStyleItems.value.filter((style) => matchesScopeQuery(style, query))
}

function categoryScopeStyles(item) {
  const query = item.search.toLowerCase()
  if (item.activeCategory === SCOPE_SEARCH_KEY) {
    return searchResultStyles(item)
  }
  const group = styleCategoryByName.value.get(item.activeCategory) || visibleScopeCategories(item)[0]
  if (!group) return []
  return query ? group.styles.filter((style) => matchesScopeQuery(style, query)) : group.styles
}

function scopePaneTitle(item) {
  if (item.activeCategory === SCOPE_SEARCH_KEY) return '搜索结果'
  return item.activeCategory || '风格'
}

/**
 * 左侧分类对应的风格编号：单风格分类显示自身编号，多风格分类显示首尾编号。
 */
function scopeCategoryCode(group) {
  const codes = [...new Set((group?.styles || []).map((style) => style.styleCode).filter(Boolean))]
  if (!codes.length) return ''
  if (codes.length === 1) return codes[0]
  return `${codes[0]}–${codes[codes.length - 1]}`
}

function handleScopeSearch(item) {
  if (item.search) {
    item.activeCategory = SCOPE_SEARCH_KEY
    return
  }
  ensureActiveCategory(item)
}

function allVisibleStylesSelected(item) {
  const styles = categoryScopeStyles(item)
  return styles.length > 0 && styles.every((style) => isStyleSelected(item, style.name))
}

function toggleAllVisibleStyles(item) {
  const styles = categoryScopeStyles(item)
  if (!styles.length) return
  const selectAll = !allVisibleStylesSelected(item)
  if (!isCategoryRestricted(item)) item.styleNames = []
  const selected = new Set(item.styleNames)
  styles.forEach((style) => {
    if (selectAll) selected.add(style.name)
    else selected.delete(style.name)
  })
  item.styleNames = [...selected]
}

function addCategoryItem() {
  categoryForm.push(createCategoryItem())
}

function removeCategoryItem(index) {
  categoryForm.splice(index, 1)
}

async function handleExportCategoryStyles() {
  if (!categoryForm.length) return
  try {
    await exportCategoryStyleScope({
      competitionName: competition.value?.name || '',
      categories: categoryForm.map((item) => ({
        name: item.name,
        styleNames: Array.isArray(item.styleNames) ? [...item.styleNames] : null,
      })),
      styles: selectedStyleItems.value,
    })
    ElMessage.success('已开始下载组别与风格 Excel')
  } catch {
    ElMessage.error('导出失败，请重试')
  }
}
const registrationWindowInfo = computed(() => resolveRegistrationWindowInfo())
const headerMetaItems = computed(() => buildHeaderMetaItems())
const stagePrimaryAction = computed(() => resolveStagePrimaryAction())
const stagePrimaryActionDisabledReason = computed(() => (
  stagePrimaryAction.value.enabled ? '' : stagePrimaryAction.value.disabledReason || '当前阶段不能执行该操作'
))
const stageSecondaryActions = computed(() => resolveStageSecondaryActions())

function resolveCollectionMethodMode(enabledMethods = []) {
  const wechat = enabledMethods.includes('WECHAT_QR')
  const bank = enabledMethods.includes('BANK_TRANSFER')
  if (wechat && bank) return 'BOTH'
  if (bank) return 'BANK'
  return 'WECHAT'
}

function clearCollectionQrLocalUrl() {
  if (collectionQrLocalUrl.value) URL.revokeObjectURL(collectionQrLocalUrl.value)
  collectionQrLocalUrl.value = ''
}

function releaseCollectionQrUrls() {
  collectionQrPreviewOpen.value = false
  clearCollectionQrLocalUrl()
  if (collectionQrRemoteUrl.value) URL.revokeObjectURL(collectionQrRemoteUrl.value)
  collectionQrRemoteUrl.value = ''
}

// 草稿/归档赛事的收款码不在公开接口暴露，预览要走带鉴权的后台文件接口取 blob。
async function loadCollectionQrPreview(assetId) {
  if (collectionQrRemoteUrl.value) URL.revokeObjectURL(collectionQrRemoteUrl.value)
  collectionQrRemoteUrl.value = ''
  if (!assetId) return
  try {
    const blob = await fetchCompetitionCollectionQr(assetId)
    collectionQrRemoteUrl.value = URL.createObjectURL(blob)
  } catch {
    collectionQrRemoteUrl.value = ''
  }
}

async function loadCollectionConfig() {
  const competitionId = competition.value?.id || route.params.id
  if (!competitionId) return
  try {
    const data = await fetchCompetitionCollection(competitionId)
    collectionConfig.value = data || null
    collectionForm.methodMode = resolveCollectionMethodMode(data?.enabledMethods || [])
    collectionForm.bankAccountName = data?.bankAccountName || ''
    collectionForm.bankAccountNo = data?.bankAccountNo || ''
    collectionForm.bankName = data?.bankName || ''
    collectionForm.collectionNote = data?.collectionNote || ''
    collectionForm.paymentContact = data?.paymentContact || ''
    collectionForm.skipPaymentConfirm = data?.skipPaymentConfirm === true
    collectionForm.paymentRemarkRequired = data?.paymentRemarkRequired === true
    collectionBaseline.value = serializeCollectionForm()
    collectionForm.qrFile = null
    qrCropFile.value = null
    qrCropSourceFile.value = null
    releaseCollectionQrUrls()
    await loadCollectionQrPreview(data?.wechatQrAssetId)
  } catch {
    collectionConfig.value = null
  }
}

function selectCollectionQr(event) {
  const file = event.target.files?.[0] || null
  event.target.value = ''
  if (!file) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    ElMessage.warning('收款码仅支持 JPG、PNG 或 WEBP 图片')
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning('收款码图片不能超过 10MB')
    return
  }
  qrCropFile.value = file
  qrCropOpen.value = true
}

async function applyCollectionQrCrop(file) {
  qrCropSourceFile.value = qrCropFile.value
  clearCollectionQrLocalUrl()
  collectionForm.qrFile = file
  collectionQrLocalUrl.value = URL.createObjectURL(file)
  qrCropOpen.value = false
  await autoSaveCollectionQr()
}

// 裁剪确认后立即保存收款码；只提交已保存的收款配置，不带上其他未保存的字段。
async function autoSaveCollectionQr() {
  const competitionId = competition.value?.id || route.params.id
  const config = collectionConfig.value
  if (!competitionId || !config || !collectionForm.qrFile) return
  collectionSaving.value = true
  try {
    const qrAssetId = (await uploadCompetitionCollectionQr(competitionId, collectionForm.qrFile)).fileAssetId
    const saved = await updateCompetitionCollection(competitionId, {
      enabledMethods: config.enabledMethods || [],
      wechatQrAssetId: qrAssetId,
      bankAccountName: config.bankAccountName || null,
      bankAccountNo: config.bankAccountNo || null,
      bankName: config.bankName || null,
      collectionNote: config.collectionNote || null,
      paymentContact: config.paymentContact || null,
      skipPaymentConfirm: config.skipPaymentConfirm === true,
      paymentRemarkRequired: config.paymentRemarkRequired === true,
    })
    if (saved) collectionConfig.value = saved
    collectionForm.qrFile = null
    qrCropSourceFile.value = null
    clearCollectionQrLocalUrl()
    await loadCollectionQrPreview(saved?.wechatQrAssetId || qrAssetId)
    ElMessage.success('收款码已更新')
  } catch {
    ElMessage.warning('收款码自动保存失败，请点击「保存收款配置」重试')
  } finally {
    collectionSaving.value = false
  }
}

async function adjustCollectionQr() {
  if (qrCropSourceFile.value) {
    qrCropFile.value = qrCropSourceFile.value
    qrCropOpen.value = true
    return
  }
  if (!collectionQrRemoteUrl.value) return
  try {
    const blob = await (await fetch(collectionQrRemoteUrl.value)).blob()
    qrCropFile.value = new File([blob], 'qr-code.png', { type: blob.type || 'image/png' })
    qrCropOpen.value = true
  } catch {
    ElMessage.warning('收款码读取失败，请重新上传')
  }
}

function serializeCollectionForm() {
  return JSON.stringify({
    methodMode: collectionForm.methodMode,
    bankAccountName: collectionForm.bankAccountName,
    bankAccountNo: collectionForm.bankAccountNo,
    bankName: collectionForm.bankName,
    collectionNote: collectionForm.collectionNote,
    paymentContact: collectionForm.paymentContact,
    skipPaymentConfirm: collectionForm.skipPaymentConfirm,
    paymentRemarkRequired: collectionForm.paymentRemarkRequired,
  })
}

async function saveCollectionConfig() {
  const competitionId = competition.value?.id || route.params.id
  if (!competitionId) return
  if (collectionWechatEnabled.value && !collectionForm.qrFile && !collectionQrAssetId.value) {
    ElMessage.warning('请上传收款码')
    return
  }
  if (collectionBankEnabled.value && (!collectionForm.bankAccountName || !collectionForm.bankAccountNo || !collectionForm.bankName)) {
    ElMessage.warning('请完整填写收款户名、银行账号和开户银行')
    return
  }
  if (isTenantCompetition.value && !collectionForm.paymentContact.trim()) {
    ElMessage.warning('请填写付款咨询联系（微信号或手机号）')
    return
  }
  collectionSaving.value = true
  try {
    let qrAssetId = collectionQrAssetId.value
    if (collectionWechatEnabled.value && collectionForm.qrFile) {
      qrAssetId = (await uploadCompetitionCollectionQr(competitionId, collectionForm.qrFile)).fileAssetId
    }
    const saved = await updateCompetitionCollection(competitionId, {
      enabledMethods: collectionEnabledMethods.value,
      wechatQrAssetId: qrAssetId,
      bankAccountName: collectionBankEnabled.value ? collectionForm.bankAccountName : null,
      bankAccountNo: collectionBankEnabled.value ? collectionForm.bankAccountNo : null,
      bankName: collectionBankEnabled.value ? collectionForm.bankName : null,
      collectionNote: collectionForm.collectionNote,
      paymentContact: collectionForm.paymentContact,
      skipPaymentConfirm: collectionWechatEnabled.value && collectionForm.skipPaymentConfirm,
      paymentRemarkRequired: collectionForm.paymentRemarkRequired,
    })
    if (saved) collectionConfig.value = saved
    await loadCollectionConfig()
    ElMessage.success('收款配置已保存')
  } catch (error) {
    ElMessage.warning(error?.message || '收款配置保存失败，请稍后重试')
  } finally {
    collectionSaving.value = false
  }
}

const tabSaveAction = computed(() => {
  if (activeTab.value === 'entryConfig' && (editable.value.entryStructure || editable.value.styleLibrary || editable.value.entryFields)) {
    return { label: '保存报名配置', handler: saveEntryConfig }
  }
  if (activeTab.value === 'score' && editable.value.scoreConfigs) {
    return { label: '保存评分表', handler: saveScoreConfigs }
  }
  if (activeTab.value === 'sponsors') {
    return { label: '保存赞助商', handler: saveSponsors }
  }
  return null
})
const futureStageTasks = computed(() => buildFutureStageTasks())
const currentRound = computed(() => rounds.value.find((round) => round.id === activeRoundId.value)
  || (String(competition.value?.currentRound?.id || '') === String(activeRoundId.value || '') ? competition.value?.currentRound : null)
  || rounds.value[0]
  || competition.value?.currentRound
  || firstRoundDraft)
const currentRoundTables = computed(() => currentRound.value?.tables || [])
const currentRoundIsTerminal = computed(() => isTerminalRound(currentRound.value))
const currentDraftSourceRound = computed(() => {
  if (!currentRound.value || currentRound.value.type !== 'RANKING' || currentRound.value.status !== 'DRAFT' || !currentRound.value.sourceRoundId) return null
  return rounds.value.find((round) => round.id === currentRound.value.sourceRoundId) || null
})
const canLockCurrentDraftSourceRound = computed(() => currentDraftSourceRound.value?.status === 'SUBMITTED')
const roundLockTargetRound = computed(() => rounds.value.find((round) => round.id === roundLockTargetRoundId.value) || currentRound.value)
const roundLockTargetTables = computed(() => roundLockTargetRound.value?.tables || [])
const roundLockTargetEntryCount = computed(() => new Set(roundLockTargetTables.value.flatMap((table) => table.entryUuids)).size)
const roundLockTargetIsTerminal = computed(() => isTerminalRound(roundLockTargetRound.value))
const firstRoundCreated = computed(() => rounds.value.some((round) => Number(round.roundNo) === 1))
const canReturnToSampleCheck = computed(() => (
  competition.value?.status === 'JUDGING_PREP'
    && !rounds.value.some((round) => Number(round.roundNo) === 1 && round.status !== 'DRAFT')
))
const canEditBaseJudgeTables = computed(() => Boolean(editable.value.judgeTables) && !firstRoundCreated.value)
const selectedRoundTable = computed(() => currentRoundTables.value.find((table) => table.id === selectedRoundTableId.value) || currentRoundTables.value[0])
const roundScoreDetailTable = computed(() => currentRoundTables.value.find((table) => table.id === roundScoreDetailTableId.value) || null)
const entryAutoAssignTable = computed(() => currentRoundTables.value.find((table) => table.id === entryAutoAssignTableId.value) || null)
const currentRoundTypeLabel = computed(() => (currentRound.value?.type === 'SCORE' ? '评分制' : '选择排序制'))
const currentRoundStatusText = computed(() => roundStatusLabels[currentRound.value?.status] || currentRound.value?.status || '-')
const currentRoundEntryCount = computed(() => new Set(currentRoundTables.value.flatMap((table) => table.entryUuids)).size)
const currentRoundTargetCount = computed(() => currentRoundTables.value.reduce((sum, table) => sum + Number(table.targetCount || 0), 0))
const advancedPool = computed(() => roundEntryPool.value.filter((entry) => entry.advanced))
const entryTotalPages = computed(() => Math.max(Math.ceil(entryPageTotal.value / entryPagination.pageSize), 1))
const entryVisiblePages = computed(() => buildPaginationPages(entryPagination.page, entryTotalPages.value))
const entryCategoryOptions = computed(() => competition.value?.categories || [])
const hasEntryFilters = computed(() => Boolean(
  entryFilters.keyword.trim()
  || entryFilters.deliveryStatus
  || entryFilters.paymentStatus
  || entryFilters.categoryId,
))
const paginatedRoundEntryPool = computed(() => {
  return entryPageRecords.value
})
const preplanningNotice = computed(() => {
  if (competition.value?.status === 'REGISTRATION_OPEN') {
    return '报名仍在进行，当前分桌和轮次会保留为预排草稿，不会发布给评审，新增或入库酒款后可继续调整'
  }
  if (competition.value?.status === 'JUDGING_PREP' && currentRound.value?.status === 'DRAFT') {
    return '当前处于评审准备中，退回样品入库核对会保留首轮草稿；发布前请重新核对入库酒款和分桌'
  }
  return ''
})
const overviewActionItems = computed(() => buildOverviewActionItems())
const roundCategoryFilters = computed(() => ['全部', ...new Set(currentPoolEntries.value.map((entry) => entry.categoryName).filter(Boolean))])
const currentPoolEntries = computed(() => getPoolEntriesForRound(currentRound.value))
const roundUnassignedCount = computed(() => {
  if (!currentRound.value) return 0
  const assigned = new Set(currentRoundTables.value.flatMap((table) => table.entryUuids))
  return currentPoolEntries.value.filter((entry) => !assigned.has(entry.uuid)).length
})
const championOmittedEntries = computed(() => {
  const round = currentRound.value
  if (!round || !isTerminalRound(round)) return []
  const assigned = new Set(round.tables.flatMap((table) => table.entryUuids || []))
  return (round.sourceEntryUuids || [])
    .filter((uuid) => !assigned.has(uuid))
    .map((uuid) => roundEntryPool.value.find((entry) => entry.uuid === uuid))
    .filter(Boolean)
})
const championOmittedText = computed(() => championOmittedEntries.value
  .map((entry) => [entry.categoryName, entry.name || entry.uuid].filter(Boolean).join(' · '))
  .join('、'))
const entryLookup = computed(() => {
  const entries = [...roundEntryPool.value, ...(competition.value?.entries || [])]
  return new Map(entries.map((entry) => [entry.uuid, entry]))
})
const isRoundScoreDetailRanking = computed(() => currentRound.value?.type === 'RANKING')
const roundDetailDialogTitle = computed(() => {
  if (!roundScoreDetailTable.value) return isRoundScoreDetailRanking.value ? '排序详情' : '评分详情'
  return `${roundScoreDetailTable.value.name} · ${isRoundScoreDetailRanking.value ? '排序详情' : '评分详情'}`
})
const roundScoreDetailJudges = computed(() => {
  const details = roundScoreDetailTable.value?.judgeDetails || []
  const source = details.length ? details : buildFallbackRoundScoreDetailJudges(roundScoreDetailTable.value)
  return mergeCaptainIntoRoundScoreDetailJudges(roundScoreDetailTable.value, source)
    .slice()
    .sort((left, right) => {
      const leftCaptain = isCaptainDetailJudge(left)
      const rightCaptain = isCaptainDetailJudge(right)
      if (leftCaptain !== rightCaptain) return leftCaptain ? -1 : 1
      const leftPending = Number(left.totalCount || 0) - Number(left.submittedCount || 0)
      const rightPending = Number(right.totalCount || 0) - Number(right.submittedCount || 0)
      if (leftPending !== rightPending) return rightPending - leftPending
      return String(left.judgeName || '').localeCompare(String(right.judgeName || ''), 'zh-CN')
    })
})
const roundScoreDetailEntries = computed(() => {
  const table = roundScoreDetailTable.value
  const advancedEntryUuids = new Set(table?.advancedEntryUuids || [])
  return (table?.entryUuids || []).map((uuid) => {
    const entry = entryLookup.value.get(uuid) || {}
    return {
      uuid,
      id: entry.id || null,
      name: entry.name || '未命名酒款',
      shortCode: entry.shortCode || '',
      labelCode: entry.labelCode || '',
      style: entry.style || '',
      categoryName: entry.categoryName || entry.category || '-',
      advanced: advancedEntryUuids.has(uuid),
    }
  })
})
const roundScoreDetailAdvancedEntries = computed(() => roundScoreDetailEntries.value.filter((entry) => entry.advanced))
const roundRankingDetailSlots = computed(() => getRankingSlots(roundScoreDetailTable.value || {}).map((slot) => {
  const entry = buildRoundDetailEntryDisplay(slot.uuid)
  return {
    ...slot,
    entryName: entry.name,
    entryMeta: entry.meta,
  }
}))
const roundRankingDetailStats = computed(() => {
  const table = roundScoreDetailTable.value
  const categoryRankings = table?.categoryRankings || []
  const multiGroup = categoryRankings.length > 1
  const perGroupTarget = Number(table?.targetCount || 0)
  const targetCount = multiGroup ? categoryRankings.length * perGroupTarget : perGroupTarget
  const filledCount = multiGroup
    ? categoryRankings.reduce((sum, group) => sum + Number(group.filledCount || 0), 0)
    : getFilledRankingCount(table || {})
  const captainName = getJudge(table?.captainPublicId)?.name || '未指定'
  const statusText = roundStatusLabels[table?.status] || roundStatusLabels[currentRound.value?.status] || table?.status || currentRound.value?.status || '-'
  return {
    captainName,
    candidateCount: table?.entryUuids?.length || 0,
    filledCount,
    targetCount,
    targetLabel: table?.targetMode === 'CHAMPION' ? '总冠军' : (table?.targetMode === 'MEDALS' ? '奖项名额' : '已选择'),
    statusText,
    resultStatusText: table?.targetMode === 'MEDALS'
      ? (filledCount ? `已选择 ${filledCount} 项，未选名额留空` : '暂未选择奖项')
      : (targetCount > 0 && filledCount >= targetCount ? '已完成' : `待选择 ${Math.max(0, targetCount - filledCount)} 款`),
  }
})
const roundRankingDetailCategorySections = computed(() => (roundScoreDetailTable.value?.categoryRankings || []).map((group) => ({
  categoryId: group.categoryId,
  categoryName: group.categoryName || '',
  heading: group.categoryName ? `排序结果 · ${group.categoryName}` : '排序结果',
  statusText: Number(group.filledCount || 0) > 0 ? `已选择 ${group.filledCount} 项，未选名额留空` : '暂未选择奖项',
  slots: (group.rankings || []).map((slot) => {
    const entry = buildRoundDetailEntryDisplay(slot.uuid)
    return { ...slot, entryName: entry.name, entryMeta: entry.meta }
  }),
})))
const roundRankingDetailSections = computed(() => (
  roundRankingDetailCategorySections.value.length
    ? roundRankingDetailCategorySections.value
    : [{
        categoryId: '__all__',
        heading: '排序结果',
        statusText: roundRankingDetailStats.value.resultStatusText,
        slots: roundRankingDetailSlots.value,
      }]
))
const roundScoreDetailStats = computed(() => roundScoreDetailJudges.value.reduce((summary, judge) => {
  const total = Number(judge.totalCount || 0)
  const submitted = Number(judge.submittedCount || 0)
  summary.total += total
  summary.submitted += submitted
  if (submitted < total) {
    summary.pendingJudges += 1
    if (judge.judgeName) summary.pendingJudgeNamesList.push(judge.judgeName)
  }
  summary.pendingJudgeNames = summary.pendingJudgeNamesList.join('、')
  return summary
}, { submitted: 0, total: 0, pendingJudges: 0, pendingJudgeNamesList: [], pendingJudgeNames: '' }))
const roundScoreDetailCaptainStats = computed(() => {
  const table = roundScoreDetailTable.value
  const entryCount = roundScoreDetailEntries.value.length
  const consensus = buildCountProgressFromPercent(normalizeProgress(table?.captainProgress), entryCount)
  const advanceTotal = Number(table?.targetCount || 0)
  const advanceSubmitted = Math.min(advanceTotal, Math.max(0, Number(table?.advancedCount || 0)))
  return {
    consensus,
    advance: {
      submitted: advanceSubmitted,
      total: advanceTotal,
      progress: calculateCountProgress(advanceSubmitted, advanceTotal),
      remaining: Math.max(0, advanceTotal - advanceSubmitted),
    },
  }
})
const roundScoreDetailConfirmationText = computed(() => {
  const table = roundScoreDetailTable.value
  return `${Number(table?.confirmationConfirmedCount || 0)} / ${Number(table?.confirmationRequiredCount || 0)}`
})
const roundEntryInspectTitle = computed(() => roundEntryInspectContext.value?.name || '酒款详情')
const roundEntryInspectMeta = computed(() => {
  const context = roundEntryInspectContext.value
  return [
    context?.shortCode || context?.uuid,
    context?.roundName,
    context?.tableName,
    context?.categoryName,
    context?.style,
  ].filter(Boolean).join(' · ')
})
const roundEntryInspectIssues = computed(() => buildFeedbackIssues(roundEntryInspectFeedback.value))
const canOverrideRoundScoreConfirmation = computed(() => {
  const table = roundScoreDetailTable.value
  return Boolean(
    currentRound.value?.type === 'SCORE'
      && currentRound.value?.status === 'PUBLISHED'
      && table
      && table.status === 'PUBLISHED'
      && normalizeProgress(table.captainProgress) >= 100
      && !table.confirmationReady
      && !table.confirmationOverrideFlag,
  )
})
const filteredRoundPool = computed(() => {
  const query = roundKeyword.value.toLowerCase()
  return currentPoolEntries.value
    .filter((entry) => {
      const matchesCategory = roundCategoryFilter.value === '全部' || entry.categoryName === roundCategoryFilter.value
      const matchesQuery = !query || [entry.name, entry.uuid, entry.shortCode, entry.categoryName, entry.style, entry.sourceTable]
        .filter(Boolean)
        .some((value) => String(value).toLowerCase().includes(query))
      return matchesCategory && matchesQuery
    })
    .sort((left, right) => {
      const leftAssigned = getRoundEntryAssignment(left.uuid) ? 1 : 0
      const rightAssigned = getRoundEntryAssignment(right.uuid) ? 1 : 0
      if (leftAssigned !== rightAssigned) return leftAssigned - rightAssigned
      return String(left.shortCode || left.uuid).localeCompare(String(right.shortCode || right.uuid), 'zh-CN')
    })
})
const roundValidationIssues = computed(() => buildRoundValidationIssues(currentRound.value))
const roundPublishDisabledReason = computed(() => getRoundPublishStageIssue(currentRound.value))
const canPublishCurrentRound = computed(() => currentRound.value?.status === 'DRAFT' && !roundPublishDisabledReason.value && roundValidationIssues.value.length === 0)
const roundPublishActionTitle = computed(() => (canPublishCurrentRound.value ? '' : roundPublishDisabledReason.value || roundValidationIssues.value[0] || '请先处理发布前检查'))
const roundReadinessChecks = computed(() => buildRoundReadinessChecks())
const currentRoundTargetLabel = computed(() => resolveRoundTargetLabel(currentRound.value))
const currentRoundTargetDisplay = computed(() => {
  if (!currentRound.value) return '-'
  if (currentRound.value.type !== 'SCORE') return formatRoundTargetDisplay(currentRound.value)
  const targets = [...new Set(currentRoundTables.value.map((table) => Number(table.targetCount || 0)).filter(Boolean))]
  return targets.length === 1 ? `每桌 ${targets[0]}，共 ${currentRoundTargetCount.value}` : `共 ${currentRoundTargetCount.value}`
})
const currentRoundTargetMode = computed(() => {
  const modes = new Set(currentRoundTables.value.map((table) => table.targetMode).filter(Boolean))
  if (modes.size === 1) return [...modes][0]
  return currentRound.value?.type === 'SCORE' ? 'ADVANCE_COUNT' : 'TOP_N'
})
const currentRoundTargetModeOptions = computed(() => {
  if (currentRoundTargetMode.value === 'CHAMPION' || canUseChampionTarget(currentRound.value)) {
    return [{ value: 'CHAMPION', label: '决赛轮' }]
  }
  return [
    { value: 'TOP_N', label: '普通排序轮' },
    { value: 'MEDALS', label: '组别金银铜轮' },
  ]
})
const currentRoundPublishTarget = computed(() => (currentRound.value?.type === 'RANKING' ? '桌长和参与评审' : '评审'))
const roundPublishConfirmCopy = computed(() => {
  if (championOmittedEntries.value.length) {
    return `本次决赛轮有 ${championOmittedEntries.value.length} 款组别冠军未纳入：${championOmittedText.value}。发布后这些酒款不参与总冠军评选，请确认。`
  }
  if (roundUnassignedCount.value > 0) {
    return `还有 ${roundUnassignedCount.value} 款已入库酒款未分桌，本次发布将不包含这些酒款。请确认当前桌次、人员和酒款安排无误`
  }
  return `发布后，${currentRoundPublishTarget.value}会在对应端看到本轮任务，请确认桌次、人员和酒款安排无误`
})
const roundLockConfirmTitle = computed(() => {
  const round = roundLockTargetRound.value
  if (!round) return '确认锁定当前轮次？'
  if (isTerminalRound(round)) return '确认锁定决赛轮？'
  return `确认锁定${round.name || '当前轮次'}？`
})
const roundLockConfirmCopy = computed(() => {
  const round = roundLockTargetRound.value
  if (isFeedbackOnlyCompetition.value) {
    return '锁定后，本轮评分、桌长汇总和综合评语将固定，请确认所有评审桌结果已经核对无误'
  }
  if (isTerminalRound(round)) {
    return '锁定后，总冠军排序将固定，后续进入奖项确认和结果发布，请确认决赛桌提交内容已经核对无误'
  }
  if (round?.type === 'SCORE') {
    return '锁定后，本轮评分、桌长汇总和晋级结果将固定，请确认所有评审桌结果已经核对无误'
  }
  return '锁定后，本轮排序结果将固定，并作为后续轮次或奖项确认依据，请确认桌长提交内容已经核对无误'
})
const firstRoundCompletionStatus = computed(() => buildFirstRoundCompletionStatus())
const roundReadinessTitle = computed(() => {
  if (!currentRound.value) return '还没有轮次'
  if (currentRound.value.status === 'DRAFT') {
    if (currentRound.value.isPreparationDraft) return roundValidationIssues.value.length ? `${currentRound.value.name}还需补齐` : '首轮可发布前调整'
    if (canPublishCurrentRound.value) return `${currentRound.value.name}已准备好，可以发布给${currentRoundPublishTarget.value}`
    if (roundPublishDisabledReason.value) return `${currentRound.value.name}已保存为预排草稿`
    return `${currentRound.value.name}发布前还有问题`
  }
  if (currentRound.value.status === 'PUBLISHED') return `${currentRound.value.name}已发布给${currentRoundPublishTarget.value}`
  if (currentRound.value.status === 'IN_PROGRESS') return '本轮排序进行中'
  if (currentRound.value.status === 'SUBMITTED') return currentRoundIsTerminal.value ? '决赛轮已提交，等待确认' : (currentRound.value.type === 'SCORE' ? '首轮已提交，等待确认' : '排序已提交，等待确认')
  if (currentRound.value.status === 'LOCKED') return isFeedbackOnlyCompetition.value ? '首轮诊断已锁定' : (currentRoundIsTerminal.value ? '决赛轮已锁定' : `${currentRound.value.name}已锁定`)
  return currentRoundStatusText.value
})
const roundReadinessDetail = computed(() => {
  if (!currentRound.value) return '请先创建轮次'
  if (roundValidationIssues.value.length) return roundValidationIssues.value[0]
  if (currentRound.value.status === 'DRAFT' && currentRound.value.isPreparationDraft) return roundPublishDisabledReason.value || '点击发布后会保存当前分桌，并发布给评审端'
  if (currentRound.value.status === 'DRAFT' && roundPublishDisabledReason.value) return roundPublishDisabledReason.value
  if (currentRound.value.status === 'DRAFT' && championOmittedEntries.value.length) {
    return `发布后，${championOmittedText.value}不参与总冠军评选`
  }
  if (currentRound.value.status === 'DRAFT') return currentRound.value.type === 'SCORE'
    ? '发布后，评审开始评分，桌长可查看本桌酒款并汇总结果'
    : '发布后，桌长提交排序，参与评审查看本桌候选酒款'
  if (currentRound.value.status === 'PUBLISHED') return currentRound.value.type === 'SCORE'
    ? firstRoundCompletionStatus.value.hint
    : '等待桌长提交排序结果'
  if (currentRound.value.status === 'IN_PROGRESS') return '各桌正在处理排序任务'
  if (currentRound.value.status === 'SUBMITTED') return currentRoundIsTerminal.value
    ? '确认总冠军结果无误后锁定，锁定后确认奖项'
    : (currentRound.value.type === 'SCORE' ? '桌长汇总已提交，确认无误后可以锁定本轮' : '排序结果已提交，确认无误后可以锁定本轮')
  if (currentRound.value.status === 'LOCKED') return isFeedbackOnlyCompetition.value
    ? (canPublishResults.value ? '可以发布诊断结果' : '诊断结果已固定')
    : currentRoundIsTerminal.value
    ? '总冠军结果已固定，请确认奖项并发布结果'
    : (isMedalRound(currentRound.value) ? '组别奖项已生成，下一步创建决赛轮' : (canCreateNextRound.value ? `可以创建${nextRoundName.value}` : '本轮结果已固定'))
  return roundNextStepText.value
})
const roundNextStepText = computed(() => {
  if (!currentRound.value) return '请先创建并配置首轮'
  if (currentRound.value.status === 'DRAFT') {
    if (currentRound.value.isPreparationDraft) return roundValidationIssues.value.length ? '先处理发布前检查里的问题' : (roundPublishDisabledReason.value || '点击发布，让评审开始首轮评分')
    if (roundPublishDisabledReason.value) return roundPublishDisabledReason.value
    return canPublishCurrentRound.value ? `点击发布，让${currentRoundPublishTarget.value}开始${currentRound.value.name}` : '先处理发布前检查里的问题'
  }
  if (currentRound.value.status === 'PUBLISHED') return '等待评审评分完成，再由桌长汇总首轮结果'
  if (currentRound.value.status === 'IN_PROGRESS') return '等待桌长提交排序'
  if (currentRound.value.status === 'SUBMITTED') return currentRoundIsTerminal.value ? '确认总冠军后锁定决赛轮' : (canCreateNextRound.value ? `可先创建${nextRoundName.value}草稿安排桌次和人员` : '确认本轮无误后锁定')
  if (currentRound.value.status === 'LOCKED') return isFeedbackOnlyCompetition.value
    ? (canPublishResults.value ? '进入结果发布页发布诊断结果' : '本轮诊断已锁定')
    : currentRoundIsTerminal.value
    ? '进入结果发布页确认奖项'
    : (advancedPool.value.length ? '晋级酒款已准备好，可创建下一轮' : '本轮已锁定')
  return '继续推进当前轮次'
})
const canCreateNextRound = computed(() => {
  if (isFeedbackOnlyCompetition.value) return false
  const lastRound = rounds.value[rounds.value.length - 1]
  if (!lastRound || isTerminalRound(lastRound)) return false
  if (['PUBLISHED', 'IN_PROGRESS', 'SUBMITTED'].includes(lastRound.status)) return true
  if (lastRound.status !== 'LOCKED') return false
  const hasPendingRound = rounds.value.some((round) => ['DRAFT', 'PUBLISHED', 'IN_PROGRESS', 'SUBMITTED'].includes(round.status))
  return !hasPendingRound
})
const createNextRoundIsEarlyDraft = computed(() => {
  const lastRound = rounds.value[rounds.value.length - 1]
  return Boolean(lastRound && lastRound.status !== 'LOCKED')
})
const createRoundCandidatePool = computed(() => {
  if (!createNextRoundIsEarlyDraft.value) return advancedPool.value
  const sourceRound = rounds.value[rounds.value.length - 1]
  const submittedEntryUuids = new Set((sourceRound?.tables || [])
    .filter((table) => ['SUBMITTED', 'LOCKED'].includes(table.status))
    .flatMap((table) => table.entryUuids || []))
  return advancedPool.value.filter((entry) => submittedEntryUuids.has(entry.uuid))
})
const createNextRoundButtonText = computed(() => (createNextRoundIsEarlyDraft.value ? `提前创建${nextRoundName.value}草稿` : `创建${nextRoundName.value}`))
const nextRoundNumber = computed(() => rounds.value.length + 1)
const nextRoundName = computed(() => {
  const lastRound = rounds.value[rounds.value.length - 1]
  return isMedalRound(lastRound) ? '决赛轮' : `第${toChineseNumber(nextRoundNumber.value)}轮`
})
const createRoundTargetOptions = computed(() => {
  const options = []
  if (competition.value?.status === 'RESULT_CONFIRMING') {
    options.push(buildChampionTargetOption())
    return options
  }
  if (canUseChampionTargetForNextRound()) {
    options.push(buildChampionTargetOption())
    return options
  }
  options.push(
    {
      value: 'TOP_N',
      label: '普通排序轮',
      description: '从晋级名单继续筛选，可按现场需要设置排序数量',
      defaultTargetCount: 3,
    },
    {
      value: 'MEDALS',
      label: '组别金银铜轮',
      description: '每张桌只放同一投递组别，金、银、铜可按评审结果留空',
      fixedTargetCount: 3,
    },
  )
  return options
})
const canSubmitRankingRound = computed(() => {
  if (!currentRound.value || currentRound.value.type !== 'RANKING') return false
  if (!['IN_PROGRESS', 'DRAFT'].includes(currentRound.value.status)) return false
  return currentRound.value.tables.every((table) => table.targetMode === 'MEDALS'
    ? getFilledRankingCount(table) > 0
    : getFilledRankingCount(table) === Number(table.targetCount || 0))
})
const currentRoundMetrics = computed(() => buildCurrentRoundMetrics())
const roundPyramidNodes = computed(() => buildRoundPyramidNodes())
const currentRoundTableSummaries = computed(() => currentRoundTables.value.map((table) => buildRoundTableSummary(table)))
const roundTodoHint = computed(() => buildRoundTodoHint())
const advancedCategoryStats = computed(() => (
  [...new Set(createRoundCandidatePool.value.map((entry) => entry.categoryName).filter(Boolean))]
    .map((category) => ({ category }))
))
const entryAutoAssignCategoryOptions = computed(() => {
  const map = new Map()
  currentPoolEntries.value.forEach((entry) => {
    const key = entry.categoryId
    if (key == null) return
    const current = map.get(key) || { id: key, name: entry.categoryName || '-', total: 0, unassigned: 0 }
    current.total += 1
    if (!getRoundEntryAssignment(entry.uuid)) current.unassigned += 1
    map.set(key, current)
  })
  return [...map.values()].sort((a, b) => a.name.localeCompare(b.name, 'zh-CN'))
})
const entryBoxNumberOptions = computed(() => [...new Set(
  [...roundEntryPool.value, ...(competition.value?.entryPool || [])]
    .map((entry) => String(entry.boxNumber || '').trim())
    .filter(Boolean),
)].sort((left, right) => left.localeCompare(right, 'zh-CN')))
const entryAutoAssignSelectedCategory = computed(() => entryAutoAssignCategoryOptions.value
  .find((option) => option.id === entryAutoAssignForm.categoryId) || null)
const entryAutoAssignStats = computed(() => {
  const selected = entryAutoAssignSelectedCategory.value
  const total = selected?.total ?? currentPoolEntries.value.length
  const unassigned = selected?.unassigned ?? currentPoolEntries.value.filter((entry) => !getRoundEntryAssignment(entry.uuid)).length
  const quantity = Math.max(Number(entryAutoAssignForm.quantity || 1), 1)
  return {
    total,
    unassigned,
    adding: Math.min(quantity, unassigned),
  }
})
const roundRestructureText = computed(() => rounds.value.map((round) => `${round.name} ${round.tables.length}桌`).join(' -> '))
const isFeedbackOnlyCompetition = computed(() => competition.value?.competitionType === 'FEEDBACK_ONLY')
const awardDrafts = computed(() => competition.value?.awardResults || [])
const championAwards = computed(() => awardDrafts.value.filter((award) => award.awardType === 'CHAMPION'))
const medalAwards = computed(() => awardDrafts.value.filter((award) => award.awardType !== 'CHAMPION'))
const awardRows = computed(() => [...championAwards.value, ...medalAwards.value])
const confirmableAwardDrafts = computed(() => awardDrafts.value.filter((award) => award.beerEntryId))
const terminalRoundLocked = computed(() => rounds.value.some((round) => isTerminalRound(round) && round.status === 'LOCKED'))
const resultsPublished = computed(() => Boolean(competition.value?.resultSetup?.published) || ['PUBLISHED', 'ARCHIVED'].includes(competition.value?.status))
const hasConfirmedAwardResults = computed(() => awardDrafts.value.some((award) => isAwardConfirmedOrPublished(award)))
const awardsConfirmed = computed(() => awardDrafts.value.length > 0 && awardDrafts.value.every((award) => isAwardConfirmedOrPublished(award)))
const hasEditableAwardResults = computed(() => awardDrafts.value.some((award) => canEditAwardSelection(award)))
const showGenerateAwardsAction = computed(() => !isFeedbackOnlyCompetition.value && !awardsConfirmed.value && !resultsPublished.value)
const showConfirmAwardsAction = computed(() => !isFeedbackOnlyCompetition.value && !awardsConfirmed.value && !resultsPublished.value)
const showPublishResultsAction = computed(() => !resultsPublished.value)
const canGenerateAwards = computed(() => !isFeedbackOnlyCompetition.value && terminalRoundLocked.value && !hasConfirmedAwardResults.value && !resultsPublished.value)
const generateAwardsDisabledReason = computed(() => {
  if (!terminalRoundLocked.value) return '请先锁定决赛轮'
  if (resultsPublished.value) return '结果已发布，不能重新生成奖项'
  if (hasConfirmedAwardResults.value) return '奖项已确认，不能重新生成'
  return ''
})
const canConfirmAwards = computed(() => (
  !isFeedbackOnlyCompetition.value
  && competition.value?.status === 'RESULT_CONFIRMING'
  && !resultsPublished.value
  && awardDrafts.value.length > 0
  && confirmableAwardDrafts.value.some((award) => award.awardType === 'MEDAL' && Number(award.rankNo) >= 1 && Number(award.rankNo) <= 3)
  && championAwards.value.some((award) => award.beerEntryId)
  && hasEditableAwardResults.value
  && !hasConfirmedAwardResults.value
))
const confirmAwardsDisabledReason = computed(() => {
  if (awardsConfirmed.value) return '奖项已确认，可以上传奖状或发布结果'
  if (hasConfirmedAwardResults.value) return '奖项已确认，请先撤回确认后再调整'
  if (resultsPublished.value) return '结果已发布，不能调整奖项'
  if (competition.value?.status !== 'RESULT_CONFIRMING') return '请先进入结果确认阶段'
  if (!awardDrafts.value.length) return '请先生成奖项'
  if (!confirmableAwardDrafts.value.some((award) => award.awardType === 'MEDAL' && Number(award.rankNo) >= 1 && Number(award.rankNo) <= 3)) return '至少确认 1 个组别奖项'
  if (!championAwards.value.some((award) => award.beerEntryId)) return '请选择全场总冠军'
  return ''
})
const medalsConfirmed = computed(() => Boolean(competition.value?.resultSetup?.medalsReady) || areMedalAwardsConfirmedLocally())
const championConfirmed = computed(() => Boolean(competition.value?.resultSetup?.championReady) || awardDrafts.value.some((award) => award.awardType === 'CHAMPION' && ['CONFIRMED', 'PUBLISHED'].includes(award.status)))
const finalRoundLocked = computed(() => Boolean(competition.value?.resultSetup?.terminalRoundLocked) || terminalRoundLocked.value)
const canPublishResults = computed(() => Boolean(competition.value?.resultSetup?.canPublishResults) && !resultsPublished.value)
const publishResultsDisabledReason = computed(() => {
  if (resultsPublished.value) return '结果已发布'
  const pending = resultChecks.value.find((item) => !item.done)
  return pending ? pending.label : ''
})
const certificateUploadedCount = computed(() => awardDrafts.value.filter((award) => award.certificateUploaded).length)
const certificateTotalCount = computed(() => confirmableAwardDrafts.value.length || awardDrafts.value.length)
const certificateCheck = computed(() => ({
  label: `奖状 ${certificateUploadedCount.value} / ${certificateTotalCount.value}`,
  done: certificateTotalCount.value === 0 || certificateUploadedCount.value === certificateTotalCount.value,
  status: certificateTotalCount.value === 0 || certificateUploadedCount.value === certificateTotalCount.value ? '完成' : '可后补',
}))
const resultPathEntries = computed(() => roundEntryPool.value.filter((entry) => entry.advanced || getEntryAward(entry.uuid)).slice(0, 8))
const feedbackEntryCount = computed(() => {
  const setupCount = Number(competition.value?.resultSetup?.feedbackEntryCount)
  if (Number.isFinite(setupCount) && setupCount > 0) return setupCount
  return currentRound.value?.type === 'SCORE'
    ? currentRoundEntryCount.value
    : roundEntryPool.value.filter((entry) => entry.stored).length
})
const feedbackFinalScoreCount = computed(() => {
  const setupCount = Number(competition.value?.resultSetup?.feedbackFinalizedCount)
  if (Number.isFinite(setupCount)) return Math.min(setupCount, feedbackEntryCount.value)
  if (currentRound.value?.type === 'SCORE') {
    return currentRoundTables.value.reduce((sum, table) => {
      const explicitCount = Number(table.finalCount)
      if (Number.isFinite(explicitCount)) return sum + Math.min(explicitCount, table.entryUuids?.length || 0)
      return sum + buildCountProgressFromPercent(table.captainProgress, table.entryUuids?.length || 0).submitted
    }, 0)
  }
  return Number(competition.value?.progressSummary?.finalized || 0)
})
const feedbackEvaluatedCount = computed(() => {
  const setupCount = Number(competition.value?.resultSetup?.feedbackEvaluatedCount)
  if (Number.isFinite(setupCount)) return Math.min(setupCount, feedbackEntryCount.value)
  if (currentRound.value?.type === 'SCORE') {
    return currentRoundTables.value.reduce((sum, table) => sum + Math.min(Number(table.evaluatedCount || 0), table.entryUuids?.length || 0), 0)
  }
  return 0
})
const feedbackFinalizedCount = computed(() => (
  finalRoundLocked.value || resultsPublished.value
    ? feedbackEvaluatedCount.value
    : feedbackFinalScoreCount.value
))
const feedbackPublishSummary = computed(() => {
  if (resultsPublished.value) return '诊断结果已发布'
  if (!finalRoundLocked.value) return '等待首轮评审锁定'
  return canPublishResults.value ? '可以发布给厂商和公开结果页' : '还有诊断记录待生成'
})
const resultChecks = computed(() => {
  if (isFeedbackOnlyCompetition.value) {
    const diagnosisGenerated = feedbackEntryCount.value > 0 && feedbackEvaluatedCount.value >= feedbackEntryCount.value
    return [
      { label: '首轮评审已锁定', done: finalRoundLocked.value },
      { label: '诊断记录已生成', done: diagnosisGenerated },
      { label: '可发布给厂商和公开结果页', done: (finalRoundLocked.value && diagnosisGenerated && canPublishResults.value) || resultsPublished.value },
    ]
  }
  return [
    { label: '组别奖项已确认', done: medalsConfirmed.value },
    { label: '总冠军已确认', done: championConfirmed.value },
    { label: '决赛轮已锁定', done: finalRoundLocked.value },
  ]
})

const selectedTable = computed(() => judgeTableForm.find((table) => table.localId === selectedTableLocalId.value))
const judgeMetrics = computed(() => ({
  assigned: judgeAssignmentForm.length,
  captain: countAssignedRole('CAPTAIN'),
  professional: countAssignedRole('PROFESSIONAL'),
  cross: countAssignedRole('CROSS'),
}))
const judgeFilterCounts = computed(() => ({
  ALL: judgePool.value.filter((judge) => isJudgeActive(judge)).length,
  UNASSIGNED: judgePool.value.filter((judge) => isJudgeActive(judge) && !isAssigned(judge.publicId)).length,
}))
const validationIssues = computed(() => {
  const issues = []
  if (!judgeTableForm.length) issues.push('至少需要创建 1 张基础桌')
  const tableNames = judgeTableForm.map((table) => table.tableName?.trim() || '')
  const duplicateTableNames = tableNames.filter((name, index, list) => name && list.indexOf(name) !== index)
  if (duplicateTableNames.length) issues.push(`基础桌名称不能重复：${duplicateTableNames[0]}`)
  judgeTableForm.forEach((table) => issues.push(...tableValidationIssues(table)))
  const duplicateJudgeIds = judgeAssignmentForm
    .map((assignment) => assignment.judgePublicId)
    .filter((judgePublicId, index, list) => list.indexOf(judgePublicId) !== index)
  new Set(duplicateJudgeIds).forEach((judgePublicId) => {
    issues.push(`${getJudge(judgePublicId)?.name || '某位评审'}在本场比赛中被重复分配`)
  })
  return issues
})
const filteredJudgePool = computed(() => {
  const pool = judgePool.value.filter((judge) => {
    if (!isJudgeActive(judge)) return false
    if (usesRoundJudgePool.value) return true
    return judgeRoleFilter.value === 'ALL'
      || (judgeRoleFilter.value === 'UNASSIGNED' && !isAssigned(judge.publicId))
  })
  if (!usesRoundJudgePool.value) return pool
  return [...pool].sort(compareRoundJudgePoolOrder)
})
const disabledJudgePool = computed(() => judgePool.value
  .filter((judge) => !isJudgeActive(judge))
  .sort(compareRoundJudgePoolOrder))
const feedbackStatusOptions = [
  { value: 'all', label: '全部' },
  { value: 'comment_missing', label: '待评价' },
  { value: 'awaiting_captain', label: '待汇总' },
]
const feedbackAdvanceOptions = [
  { value: 'all', label: '全部' },
  { value: 'advanced', label: '晋级酒款' },
]
const feedbackJudgeTypeOptions = [
  { value: '全部', label: '全部' },
  { value: 'PROFESSIONAL', label: '专业评审' },
  { value: 'CROSS', label: '跨界评审' },
]
const feedbackTableOptions = computed(() => buildFeedbackOptions(feedbackFilterOptions.tableNames.length
  ? feedbackFilterOptions.tableNames
  : feedbackReviewEntries.value.map((entry) => entry.tableName)))
const feedbackCategoryOptions = computed(() => buildFeedbackOptions(feedbackFilterOptions.categoryNames.length
  ? feedbackFilterOptions.categoryNames
  : feedbackReviewEntries.value.map((entry) => entry.categoryName)))
const feedbackFilteredEntries = computed(() => {
  const keyword = feedbackFilters.keyword.trim().toLowerCase()
  return feedbackReviewEntries.value.filter((entry) => {
    if (feedbackFilters.tableName !== '全部' && entry.tableName !== feedbackFilters.tableName) return false
    if (feedbackFilters.categoryName !== '全部' && entry.categoryName !== feedbackFilters.categoryName) return false
    if (feedbackFilters.status !== 'all' && entry.status !== feedbackFilters.status) return false
    if (feedbackFilters.advanced === 'advanced' && entry.advanced !== true) return false
    if (feedbackFilters.judgeType !== '全部' && !(entry.judges || []).some((judge) => judge.role === feedbackFilters.judgeType)) return false
    if (!keyword) return true
    return [
      entry.entryName,
      entry.labelCode,
      entry.shortCode,
      entry.beerUuid,
      entry.categoryName,
      entry.style,
    ].filter(Boolean).some((value) => String(value).toLowerCase().includes(keyword))
  })
})
const feedbackTotalPages = computed(() => Math.max(Math.ceil((feedbackServerMode.value ? feedbackServerTotal.value : feedbackFilteredEntries.value.length) / feedbackPagination.pageSize), 1))
const feedbackVisiblePages = computed(() => buildPaginationPages(feedbackPagination.page, feedbackTotalPages.value))
const feedbackPageEntries = computed(() => {
  if (feedbackServerMode.value) return feedbackReviewEntries.value
  const start = (feedbackPagination.page - 1) * feedbackPagination.pageSize
  return feedbackFilteredEntries.value.slice(start, start + feedbackPagination.pageSize)
})
const selectedFeedbackEntry = computed(() => {
  const selected = feedbackPageEntries.value.find((entry) => feedbackEntryKey(entry) === selectedFeedbackEntryKey.value)
  return selected || feedbackPageEntries.value[0] || null
})
const selectedFeedbackIssues = computed(() => buildFeedbackIssues(selectedFeedbackEntry.value))
const feedbackEditorTitle = computed(() => (feedbackEditor.type === 'captain' ? '编辑桌长综合评语' : '编辑评审评语'))
const feedbackEditorSubtitle = computed(() => {
  if (feedbackEditor.type === 'captain') return isFeedbackOnlyCompetition.value ? '只修改文字，不调整共识分' : '只修改文字，不调整共识分和晋级状态'
  return '只修改维度评语，不调整评分'
})
const feedbackEditorEffectiveText = computed(() => {
  if (feedbackEditor.type === 'captain') return feedbackEditor.comments
  return feedbackEditor.dimensions.map((item) => item.note || '').join('')
})
const feedbackEditorEffectiveLength = computed(() => countEffectiveChars(feedbackEditorEffectiveText.value))
const canSubmitFeedbackEditor = computed(() => (
  feedbackEditor.visible
  && !feedbackEditor.saving
  && feedbackEditor.scoreRecordId
  && feedbackEditorEffectiveLength.value > 0
  && String(feedbackEditor.reason || '').trim().length > 0
))
const sponsorLogoCropGeometry = computed(() => {
  const imageWidth = Number(sponsorLogoCrop.imageWidth) || 1
  const imageHeight = Number(sponsorLogoCrop.imageHeight) || 1
  const imageRatio = imageWidth / imageHeight
  const frameRatio = sponsorLogoCropOutputWidth / sponsorLogoCropOutputHeight
  const baseWidthPercent = imageRatio >= frameRatio ? (imageRatio / frameRatio) * 100 : 100
  const baseHeightPercent = imageRatio >= frameRatio ? 100 : (frameRatio / imageRatio) * 100
  const widthPercent = baseWidthPercent * sponsorLogoCrop.scale
  const heightPercent = baseHeightPercent * sponsorLogoCrop.scale
  return {
    widthPercent,
    heightPercent,
    maxX: Math.max(0, (widthPercent - 100) / 2),
    maxY: Math.max(0, (heightPercent - 100) / 2),
  }
})
const sponsorLogoCropImageStyle = computed(() => ({
  width: `${sponsorLogoCropGeometry.value.widthPercent}%`,
  height: `${sponsorLogoCropGeometry.value.heightPercent}%`,
  left: `calc(50% + ${sponsorLogoCrop.x}%)`,
  top: `calc(50% + ${sponsorLogoCrop.y}%)`,
}))

onMounted(() => {
  loadDetail()
  nextTick(setupStyleDistributionObserver)
  roundProgressPollTimer = window.setInterval(refreshRoundProgress, roundProgressPollIntervalMs)
  window.addEventListener('beforeunload', handleAllocationBeforeUnload)
})
onUnmounted(() => {
  releaseCollectionQrUrls()
  if (roundProgressPollTimer) window.clearInterval(roundProgressPollTimer)
  if (judgePoolSearchTimer) clearTimeout(judgePoolSearchTimer)
  clearRoundTableNameAutoSave()
  if (styleDistributionResizeObserver) styleDistributionResizeObserver.disconnect()
  closeSponsorLogoCrop()
  window.removeEventListener('beforeunload', handleAllocationBeforeUnload)
})
onBeforeRouteLeave(async () => flushAllocationDraftBeforeNavigation())
onBeforeRouteUpdate(async (to, from) => {
  if (String(to.params.id || '') === String(from.params.id || '')) {
    if (normalizeDetailTab(to.query.tab) !== normalizeDetailTab(from.query.tab)
      && (activeTab.value === 'judges' || isCurrentRoundAllocationDirty())) {
      return flushAllocationDraftBeforeNavigation()
    }
    return true
  }
  return flushAllocationDraftBeforeNavigation()
})
watch(() => route.params.id, loadDetail)
watch(() => route.query.tab, (tab) => {
  const nextTab = normalizeDetailTab(tab)
  if (nextTab !== activeTab.value) {
    const visibleTab = detailTabs.value.find((item) => item.key === nextTab)
    activeTab.value = visibleTab?.enabled ? nextTab : 'overview'
  }
})
watch(activeTab, (tab) => {
  syncActiveTabQuery(tab)
  loadActiveTabData(tab)
})
watch(() => competition.value?.id, () => {
  if (activeTab.value === 'feedback') loadFeedbackReview()
  if (activeTab.value === 'analysis') loadCompetitionAnalytics(true)
})
watch(
  () => [
    competition.value?.id,
    competition.value?.status,
    competition.value?.beerCoinSettlement?.chargedQuantity,
    competition.value?.beerCoinSettlement?.requiredQuantity,
  ].join(':'),
  () => loadBeerCoinOverview(),
  { immediate: true },
)
watch(() => currentRound.value?.status, () => {
  if (activeTab.value === 'rounds') refreshRoundProgress()
})
watch([
  () => judgeTableForm.map((table) => `${table.localId}:${table.tableName}`).join('|'),
  () => judgeAssignmentForm.map((assignment) => `${assignment.localId}:${assignment.tableLocalId}:${assignment.judgePublicId}:${assignment.role}`).join('|'),
], () => {
  if (!rounds.value.some((round) => round.roundNo === 1)) syncFirstRoundDraftTables()
})
watch(judgeKeyword, () => {
  if (judgePoolSearchTimer) clearTimeout(judgePoolSearchTimer)
  judgePoolSearchTimer = setTimeout(() => {
    judgePoolSearchTimer = null
    loadJudgePool({ force: true })
  }, 300)
})
watch(entryAutoAssignStats, (stats) => {
  const maxQuantity = Math.max(stats.unassigned, 1)
  if (Number(entryAutoAssignForm.quantity || 1) > maxQuantity) {
    entryAutoAssignForm.quantity = maxQuantity
  }
})
watch([styleCategorySummary, activeTab], () => {
  nextTick(() => {
    if (!styleDistributionResizeObserver && styleDistributionListRef.value) {
      setupStyleDistributionObserver()
      return
    }
    updateStyleDistributionOverflow()
  })
}, { immediate: true })
watch(feedbackFilteredEntries, (entries) => {
  feedbackPagination.page = Math.min(feedbackPagination.page, feedbackTotalPages.value)
  if (!entries.length) {
    selectedFeedbackEntryKey.value = ''
    return
  }
  if (!feedbackPageEntries.value.some((entry) => feedbackEntryKey(entry) === selectedFeedbackEntryKey.value)) {
    selectedFeedbackEntryKey.value = feedbackEntryKey(feedbackPageEntries.value[0] || entries[0])
  }
})
const entryBoxAssignPreview = computed(() => {
  const boxNumber = String(entryAutoAssignForm.boxNumber || '').trim()
  if (!boxNumber) return { total: 0, assigned: 0, entries: [] }
  const matchingEntries = currentPoolEntries.value.filter((entry) => String(entry.boxNumber || '').trim() === boxNumber)
  const entries = matchingEntries.filter((entry) => !getRoundEntryAssignment(entry.uuid))
  return {
    total: matchingEntries.length,
    assigned: matchingEntries.length - entries.length,
    entries,
  }
})
const entryCodeAssignPreview = computed(() => buildEntryCodeAssignPreview(entryAutoAssignForm.codes))
const entryAutoAssignSubmitDisabled = computed(() => {
  if (entryAutoAssignForm.mode === 'codes') {
    return entryCodeAssignPreview.value.entries.length === 0 || entryCodeAssignPreview.value.issues.length > 0
  }
  if (entryAutoAssignForm.mode === 'box') {
    return !String(entryAutoAssignForm.boxNumber || '').trim() || entryBoxAssignPreview.value.entries.length === 0
  }
  return !entryAutoAssignForm.categoryId || entryAutoAssignStats.value.unassigned === 0
})
watch(feedbackPageEntries, (entries) => {
  if (pendingFeedbackEntryKey.value && entries.some((entry) => feedbackEntryKey(entry) === pendingFeedbackEntryKey.value)) {
    selectedFeedbackEntryKey.value = pendingFeedbackEntryKey.value
    pendingFeedbackEntryKey.value = ''
    return
  }
  if (entries.length && !entries.some((entry) => feedbackEntryKey(entry) === selectedFeedbackEntryKey.value)) {
    selectedFeedbackEntryKey.value = feedbackEntryKey(entries[0])
  }
})
watch(feedbackFilters, () => {
  feedbackPagination.page = 1
  if (activeTab.value === 'feedback') loadFeedbackReview(true)
}, { deep: true })
watch(() => sponsorLogoCrop.scale, clampSponsorLogoCropOffset)
watch(() => entryAutoAssignForm.boxNumber, (value) => {
  const normalized = String(value || '').slice(0, 20)
  if (normalized !== value) entryAutoAssignForm.boxNumber = normalized
})
watch(() => businessConfirm.boxNumber, (value) => {
  const normalized = String(value || '').slice(0, 20)
  if (normalized !== value) businessConfirm.boxNumber = normalized
})

function buildPaginationPages(page, totalPages) {
  const currentPage = Math.min(Math.max(Number(page) || 1, 1), totalPages)
  const start = Math.max(1, currentPage - 2)
  const end = Math.min(totalPages, start + 4)
  return Array.from({ length: end - start + 1 }, (_, index) => start + index)
}

function changeEntryPage(page) {
  entryPagination.page = Math.min(Math.max(page, 1), entryTotalPages.value)
  loadEntryPage()
}

function changeEntryPageSize() {
  entryPagination.page = 1
  loadEntryPage()
}

function applyEntryFilters() {
  entryPagination.page = 1
  loadEntryPage()
}

function resetEntryFilters() {
  Object.assign(entryFilters, {
    keyword: '',
    deliveryStatus: '',
    paymentStatus: '',
    categoryId: '',
  })
  applyEntryFilters()
}

function changeFeedbackPage(page) {
  feedbackPagination.page = Math.min(Math.max(page, 1), feedbackTotalPages.value)
  if (feedbackServerMode.value) loadFeedbackReview(true)
}

function changeFeedbackPageSize() {
  feedbackPagination.page = 1
  if (feedbackServerMode.value) loadFeedbackReview(true)
}

function hasFeedbackFilters() {
  return Boolean(feedbackFilters.keyword.trim()
    || feedbackFilters.tableName !== '全部'
    || feedbackFilters.categoryName !== '全部'
    || feedbackFilters.judgeType !== '全部'
    || feedbackFilters.status !== 'all'
    || feedbackFilters.advanced !== 'all')
}

async function loadDetail() {
  const competitionKey = String(route.params.id || '')
  const requestGeneration = ++detailRequestGeneration
  roundProgressRequestGeneration++
  loading.value = true
  competition.value = null
  beerCoinOverview.value = null
  collectionConfig.value = null
  releaseCollectionQrUrls()
  resetLoadedSections()
  try {
    const data = await fetchCompetitionOverview(competitionKey)
    if (!isCurrentCompetitionRequest(competitionKey, requestGeneration)) return
    allocationDraftDirtyVersions.clear()
    competition.value = normalizeDetail(data)
    competitionAnalytics.value = null
    competitionAnalyticsCompetitionId.value = null
    resetForms()
    applyRoundState()
    ensureActiveTabAvailable()
    if (activeTab.value === 'analysis') {
      await loadCompetitionAnalytics(true)
    }
    await loadActiveTabData(activeTab.value)
  } finally {
    if (isCurrentCompetitionRequest(competitionKey, requestGeneration)) loading.value = false
  }
}

async function refreshRoundProgress(force = false) {
  if (!force && !shouldRefreshRoundProgress()) return
  const competitionKey = currentCompetitionKey()
  const detailGeneration = detailRequestGeneration
  const requestGeneration = ++roundProgressRequestGeneration
  const preferredRoundId = activeRoundId.value
  const preferredTableId = selectedRoundTableId.value
  try {
    const data = await fetchCompetitionProgress(competitionKey)
    if (!isCurrentCompetitionRequest(competitionKey, detailGeneration)
      || requestGeneration !== roundProgressRequestGeneration) return
    competition.value = normalizeDetail({
      ...competition.value,
      progressSummary: data.progressSummary,
      rounds: data.rounds,
      currentRound: data.currentRound,
    })
    loadedSectionCompetitionIds.rounds = currentCompetitionKey()
    applyRoundState(preferredRoundId, { preferredTableId, keepEntrySelection: true })
    ensureActiveTabAvailable()
  } catch {
    // 现场进度静默刷新失败时保留当前页面状态
  }
}

async function loadActiveTabData(tab) {
  if (!competition.value) return
  if (tab === 'sponsors') {
    await loadSponsors()
    return
  }
  if (tab === 'entryConfig') {
    await loadStyleLibraries()
    return
  }
  if (tab === 'entries') {
    await loadEntryPage()
    return
  }
  if (tab === 'judges') {
    await Promise.all([loadEntryPool(), loadJudgePool(), refreshRoundProgress(true)])
    return
  }
  if (tab === 'rounds') {
    await Promise.all([loadEntryPool(), loadJudgePool(), refreshRoundProgress(true)])
    return
  }
  if (tab === 'results') {
    await Promise.all([loadEntryPool(), loadResultsWorkspace(), refreshRoundProgress(true)])
    return
  }
  if (tab === 'feedback') {
    await loadFeedbackReview()
    return
  }
  if (tab === 'analysis') {
    await loadCompetitionAnalytics()
    return
  }
  if (tab === 'baseInfo' && isTenantCompetition.value && !collectionConfig.value) {
    await loadCollectionConfig()
  }
}

function resetLoadedSections() {
  Object.keys(loadedSectionCompetitionIds).forEach((key) => {
    loadedSectionCompetitionIds[key] = ''
  })
}

function currentCompetitionKey() {
  return String(competition.value?.id || route.params.id || '')
}

function isCurrentCompetitionRequest(competitionKey, requestGeneration = detailRequestGeneration) {
  return matchesCompetitionRequest(
    { competitionId: competitionKey, generation: requestGeneration },
    { competitionId: route.params.id, generation: detailRequestGeneration },
  )
}

async function loadSponsors() {
  const competitionKey = currentCompetitionKey()
  const requestGeneration = detailRequestGeneration
  if (!competitionKey || loadedSectionCompetitionIds.sponsors === competitionKey) return
  const sponsors = await fetchCompetitionSponsors(competitionKey)
  if (!isCurrentCompetitionRequest(competitionKey, requestGeneration)) return
  competition.value = normalizeDetail({ ...competition.value, sponsors: sponsors || [] })
  loadedSectionCompetitionIds.sponsors = competitionKey
  resetSponsorForm()
}

async function loadEntryPool() {
  const competitionKey = currentCompetitionKey()
  const requestGeneration = detailRequestGeneration
  if (!competitionKey || loadedSectionCompetitionIds.entryPool === competitionKey) return
  const entryPool = await fetchCompetitionEntryPool(competitionKey)
  if (!isCurrentCompetitionRequest(competitionKey, requestGeneration)) return
  competition.value = normalizeDetail({
    ...competition.value,
    entries: entryPool || [],
    entryPool: entryPool || [],
  })
  loadedSectionCompetitionIds.entryPool = competitionKey
  roundEntryPool.value = [...competition.value.entryPool]
  entryPagination.page = 1
}

async function loadEntryPage() {
  const competitionKey = currentCompetitionKey()
  const requestGeneration = detailRequestGeneration
  if (!competitionKey) return
  try {
    const data = await fetchAdminEntries({
      competitionId: competitionKey,
      page: entryPagination.page,
      pageSize: entryPagination.pageSize,
      keyword: entryFilters.keyword.trim() || undefined,
      paymentStatus: entryFilters.paymentStatus || undefined,
      deliveryStatus: entryFilters.deliveryStatus || undefined,
      categoryId: entryFilters.categoryId || undefined,
    })
    if (!isCurrentCompetitionRequest(competitionKey, requestGeneration)) return
    entryPageRecords.value = data?.records || []
    entryPageTotal.value = Number(data?.total || 0)
    if (entryPagination.page > entryTotalPages.value) {
      entryPagination.page = entryTotalPages.value
      await loadEntryPage()
    }
  } catch {
    entryPageRecords.value = []
    entryPageTotal.value = 0
    ElMessage.error('参赛酒款加载失败')
  }
}

async function loadBeerCoinOverview() {
  beerCoinOverview.value = null
  beerCoinWalletFailed.value = false
  if (!isOrganizerAdmin.value || competition.value?.beerCoinSettlement?.applicable !== true) {
    beerCoinWalletLoading.value = false
    return
  }
  beerCoinWalletLoading.value = true
  try {
    beerCoinOverview.value = await fetchBeerCoinOverview()
  } catch {
    // 余额读取失败必须显式告知，不能当成 0 枚余额放行发布动作。
    beerCoinWalletFailed.value = true
  } finally {
    beerCoinWalletLoading.value = false
  }
}

function goToBeerCoins() {
  router.push('/admin/beer-coins')
}

function formatInteger(value) {
  const amount = Number(value)
  return Number.isFinite(amount) ? amount.toLocaleString('zh-CN', { maximumFractionDigits: 0 }) : '0'
}

async function loadResultsWorkspace() {
  const competitionKey = currentCompetitionKey()
  const requestGeneration = detailRequestGeneration
  if (!competitionKey || loadedSectionCompetitionIds.results === competitionKey) return
  const [resultDrafts, awardRules, awardResults] = await Promise.all([
    fetchCompetitionResultDrafts(competitionKey),
    fetchCompetitionAwardRules(competitionKey),
    fetchCompetitionAwards(competitionKey),
  ])
  if (!isCurrentCompetitionRequest(competitionKey, requestGeneration)) return
  competition.value = normalizeDetail({
    ...competition.value,
    resultDrafts: resultDrafts || [],
    awardRules: awardRules || [],
    awardResults: awardResults || [],
  })
  loadedSectionCompetitionIds.results = competitionKey
}

function shouldRefreshRoundProgress() {
  if (loading.value || activeTab.value !== 'rounds' || !competition.value) return false
  if (createRoundDialogOpen.value || entryAutoAssignDialogOpen.value || roundScoreDetailDialogOpen.value) return false
  if (typeof document !== 'undefined' && document.hidden) return false
  return currentRound.value?.type === 'SCORE' && currentRound.value?.status === 'PUBLISHED'
}

function normalizeDetailTab(tab) {
  const value = Array.isArray(tab) ? tab[0] : tab
  if (value === 'progress') return 'rounds'
  if (value === 'collection') return 'baseInfo'
  return detailTabKeys.has(value) ? value : 'overview'
}

function syncActiveTabQuery(tab) {
  if (normalizeDetailTab(route.query.tab) === tab && route.query.tab === tab) return
  router.replace({
    query: {
      ...route.query,
      tab,
    },
  }).catch(() => {})
}

async function loadJudgePool(options = {}) {
  const competitionKey = currentCompetitionKey()
  const requestGeneration = detailRequestGeneration
  if (!competitionKey) return
  if (!options.force && loadedSectionCompetitionIds.judges === competitionKey) return
  const searchToken = judgePoolSearchToken + 1
  judgePoolSearchToken = searchToken
  try {
    const data = await fetchJudges({
      competitionId: competitionKey,
      keyword: judgeKeyword.value.trim() || undefined,
    })
    if (searchToken !== judgePoolSearchToken) return
    if (!isCurrentCompetitionRequest(competitionKey, requestGeneration)) return
    judgePool.value = data || []
    loadedSectionCompetitionIds.judges = competitionKey
  } catch {
    judgePool.value = []
  }
}

async function loadFeedbackReview(force = false) {
  const competitionId = competition.value?.id || route.params.id
  if (!competitionId) return
  if (!force && feedbackReviewCompetitionId.value === competitionId && feedbackReviewEntries.value.length) return
  if (feedbackReviewLoading.value) return
  const contextChanged = feedbackReviewCompetitionId.value !== competitionId
  feedbackReviewLoading.value = true
  try {
    if (hasFeedbackFilters()) {
      const records = await fetchCompetitionFeedbackReview(competitionId)
      feedbackReviewEntries.value = records || []
      feedbackServerTotal.value = feedbackReviewEntries.value.length
      feedbackServerMode.value = false
      feedbackFilterOptions.tableNames = feedbackReviewEntries.value.map((entry) => entry.tableName)
      feedbackFilterOptions.categoryNames = feedbackReviewEntries.value.map((entry) => entry.categoryName)
    } else {
      const data = await fetchCompetitionFeedbackReviewPage(competitionId, {
        page: feedbackPagination.page,
        pageSize: feedbackPagination.pageSize,
      })
      feedbackReviewEntries.value = data?.records || []
      feedbackServerTotal.value = Number(data?.total || 0)
      feedbackServerMode.value = true
      feedbackFilterOptions.tableNames = data?.tableNames || []
      feedbackFilterOptions.categoryNames = data?.categoryNames || []
    }
    feedbackReviewCompetitionId.value = competitionId
    if (contextChanged) feedbackPagination.page = 1
    if (!feedbackReviewEntries.value.some((entry) => feedbackEntryKey(entry) === selectedFeedbackEntryKey.value)) {
      selectedFeedbackEntryKey.value = feedbackEntryKey(feedbackReviewEntries.value[0])
    }
  } catch {
    feedbackReviewEntries.value = []
    feedbackServerTotal.value = 0
    feedbackServerMode.value = true
    feedbackReviewCompetitionId.value = competitionId
    ElMessage.error('反馈数据加载失败')
  } finally {
    feedbackReviewLoading.value = false
  }
}

async function loadCompetitionAnalytics(force = false) {
  const competitionId = competition.value?.id || route.params.id
  if (!competitionId) return
  if (!force && competitionAnalyticsCompetitionId.value === competitionId && competitionAnalytics.value) return
  if (competitionAnalyticsLoading.value) return
  competitionAnalyticsLoading.value = true
  try {
    const data = await fetchCompetitionAnalytics(competitionId)
    competitionAnalytics.value = data || null
    competitionAnalyticsCompetitionId.value = competitionId
  } catch {
    competitionAnalytics.value = null
    ElMessage.error('数据分析加载失败')
  } finally {
    competitionAnalyticsLoading.value = false
  }
}

function buildFeedbackOptions(values) {
  return ['全部', ...[...new Set(values.filter(Boolean))].sort((a, b) => String(a).localeCompare(String(b), 'zh-CN'))]
}

function feedbackEntryKey(entry) {
  if (!entry) return ''
  return `${entry.roundTableId || 'table'}-${entry.beerUuid || entry.beerEntryId || ''}`
}

function formatFeedbackEntryTitle(entry) {
  if (!entry) return ''
  const name = entry.entryName || entry.labelCode || entry.beerUuid || '未命名酒款'
  const code = entry.shortCode || entry.labelCode || entry.beerUuid || ''
  return code && code !== name ? `${name} · ${code}` : name
}

function feedbackRoleLabel(role) {
  if (role === 'CAPTAIN') return '桌长个人评分'
  return roleLabels[role] || '评审'
}

function isDimensionScored(dimension) {
  if (!dimension) return false
  if (dimension.scored !== undefined && dimension.scored !== null) return Boolean(dimension.scored)
  const kind = normalizeDimensionKind(dimension.kind)
  return kind !== 'TEXT' && kind !== 'CHECK'
}

function isDimensionCheckbox(dimension) {
  if (!dimension) return false
  if (dimension.checkbox !== undefined && dimension.checkbox !== null) return Boolean(dimension.checkbox)
  return normalizeDimensionKind(dimension.kind) === 'CHECK'
}

function feedbackDimensionValue(dimension) {
  const scored = isDimensionScored(dimension)
  if (isDimensionCheckbox(dimension)) {
    const options = (dimension.selectedOptions || []).join('、') || '未选择'
    return scored ? `${dimension.score ?? '-'} / ${dimension.maxScore ?? '-'} · ${options}` : options
  }
  if (!scored) return String(dimension.note || '').trim() || '-'
  return `${dimension.score ?? '-'} / ${dimension.maxScore ?? '-'}`
}

function feedbackEditorDimensionValue(dimension) {
  const scored = isDimensionScored(dimension)
  if (isDimensionCheckbox(dimension)) {
    const options = (dimension.selectedOptions || []).join('、') || '未选择'
    return scored ? `${dimension.score ?? '-'} / ${dimension.maxScore ?? '-'} · ${options}` : options
  }
  if (!scored) return '文本输入'
  return `${dimension.score ?? '-'} / ${dimension.maxScore ?? '-'}`
}

function feedbackJudgeAnomalyLabel(anomaly) {
  const labels = {
    not_submitted: '未提交',
    comment_missing: '评价缺失',
  }
  return labels[anomaly] || ''
}

function formatJudgeDuration(value) {
  const seconds = Number(value || 0)
  if (!seconds) return ''
  const totalSeconds = Math.max(0, Math.floor(seconds))
  if (totalSeconds >= 3600) {
    const hours = Math.floor(totalSeconds / 3600)
    const minutes = Math.floor((totalSeconds % 3600) / 60)
    return `${hours}小时${minutes}分`
  }
  const minutes = Math.floor(totalSeconds / 60)
  const remain = totalSeconds % 60
  if (minutes > 0) {
    return `${minutes}分${remain}秒`
  }
  return `${remain}秒`
}

function formatFeedbackTime(value) {
  if (!value) return '-'
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return String(value)
  return new Intl.DateTimeFormat('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}

async function openFeedbackEntryDetail(entry) {
  const entryId = entry?.beerEntryId
  if (!entryId) {
    ElMessage.warning('暂无法获取该酒款详情')
    return
  }
  feedbackEntryDetailOpen.value = true
  feedbackEntryDetailLoading.value = true
  feedbackEntryDetail.value = null
  try {
    feedbackEntryDetail.value = await fetchAdminEntryDetail(entryId)
  } catch {
    feedbackEntryDetailOpen.value = false
    ElMessage.error('酒款详情加载失败')
  } finally {
    feedbackEntryDetailLoading.value = false
  }
}

function closeFeedbackEntryDetail() {
  feedbackEntryDetailOpen.value = false
  feedbackEntryDetail.value = null
}

function countEffectiveChars(text) {
  return String(text || '').replace(/\s+/g, '').length
}

function resetFeedbackEditor() {
  feedbackEditor.visible = false
  feedbackEditor.saving = false
  feedbackEditor.type = ''
  feedbackEditor.scoreRecordId = null
  feedbackEditor.expectedUpdatedAt = ''
  feedbackEditor.entryTitle = ''
  feedbackEditor.entryMeta = ''
  feedbackEditor.targetLabel = ''
  feedbackEditor.comments = ''
  feedbackEditor.reason = ''
  feedbackEditor.dimensions = []
}

function openFeedbackCommentEditor(type, entry, judge = null) {
  if (!entry) return
  resetFeedbackEditor()
  feedbackEditor.visible = true
  feedbackEditor.type = type
  feedbackEditor.entryTitle = formatFeedbackEntryTitle(entry)
  feedbackEditor.entryMeta = [entry.roundName || '首轮', entry.tableName, entry.categoryName, entry.style].filter(Boolean).join(' · ')
  if (type === 'captain') {
    const opinion = entry.captainOpinion || {}
    if (!opinion.scoreRecordId) {
      ElMessage.warning('桌长尚未提交最终意见')
      resetFeedbackEditor()
      return
    }
    feedbackEditor.scoreRecordId = opinion.scoreRecordId
    feedbackEditor.expectedUpdatedAt = opinion.updatedAt || opinion.submittedAt || ''
    feedbackEditor.targetLabel = `桌长 ${opinion.captainName || '未知桌长'}`
    feedbackEditor.comments = opinion.comments || ''
    return
  }
  if (!judge?.scoreRecordId) {
    ElMessage.warning('该评审尚未提交评分')
    resetFeedbackEditor()
    return
  }
  feedbackEditor.scoreRecordId = judge.scoreRecordId
  feedbackEditor.expectedUpdatedAt = judge.updatedAt || judge.submittedAt || ''
  feedbackEditor.targetLabel = `${judge.judgeName || '未知评审'} · ${judge.roleLabel || feedbackRoleLabel(judge.role)}`
  feedbackEditor.dimensions = (judge.dimensions || []).map((dimension) => ({
    key: dimension.key,
    label: dimension.label,
    kind: dimension.kind,
    scored: dimension.scored,
    checkbox: dimension.checkbox,
    selectionMode: dimension.selectionMode,
    selectedOptions: dimension.selectedOptions || [],
    score: dimension.score,
    maxScore: dimension.maxScore,
    note: dimension.note || '',
  }))
  feedbackEditor.comments = buildFeedbackEditorComments()
}

function closeFeedbackCommentEditor() {
  if (feedbackEditor.saving) return
  resetFeedbackEditor()
}

function buildFeedbackEditorComments() {
  if (feedbackEditor.type === 'captain') return String(feedbackEditor.comments || '').trim()
  return feedbackEditor.dimensions
    .map((dimension) => ({
      label: dimension.label || dimension.key,
      note: String(dimension.note || '').trim(),
    }))
    .filter((dimension) => dimension.note)
    .map((dimension) => `${dimension.label}：${dimension.note}`)
    .join('\n')
}

async function submitFeedbackCommentEdit() {
  if (!canSubmitFeedbackEditor.value) return
  const competitionId = competition.value?.id || route.params.id
  if (!competitionId) return
  feedbackEditor.saving = true
  const payload = {
    comments: buildFeedbackEditorComments(),
    reason: feedbackEditor.reason,
    expectedUpdatedAt: feedbackEditor.expectedUpdatedAt || null,
  }
  if (feedbackEditor.type === 'judge') {
    payload.dimensionNotes = feedbackEditor.dimensions.map((dimension) => ({
      key: dimension.key,
      note: String(dimension.note || '').trim(),
    }))
  }
  try {
    await updateCompetitionFeedbackComment(competitionId, feedbackEditor.scoreRecordId, payload)
    ElMessage.success('评价已保存')
    roundEntryInspectFeedbackCache.value = null
    resetFeedbackEditor()
    await loadFeedbackReview(true)
  } catch {
    feedbackEditor.saving = false
  }
}

function buildFeedbackIssues(entry) {
  if (!entry) return []
  const issues = []
  const missing = Math.max(0, Number(entry.personalTotal || 0) - Number(entry.personalSubmitted || 0))
  if (missing > 0) issues.push({ severity: 'blocking', message: `还有 ${missing} 位评审未提交个人评分` })
  if (!entry.captainOpinion?.submitted) {
    issues.push({ severity: 'blocking', message: '桌长尚未提交最终意见，发布后厂牌看不到最终反馈' })
  } else if (!String(entry.captainOpinion.comments || '').trim()) {
    issues.push({ severity: 'blocking', message: '桌长综合评语为空，发布后厂牌看不到最终反馈' })
  }
  ;(entry.judges || []).forEach((judge) => {
    if (judge.anomaly === 'comment_missing') {
      issues.push({ severity: 'warning', message: `评审「${judge.judgeName}」评价内容缺失` })
    }
  })
  return issues
}

function formatCommentCount(value) {
  const count = Number(value || 0)
  return count > 0 ? `${count}字` : '—'
}

function normalizeDetail(data) {
  return {
    ...data,
    date: data.competitionDate,
    categories: data.categories || [],
    styles: data.styles || [],
    entryFields: data.entryFields || [],
    judgeTables: data.judgeTables || [],
    scoreConfigs: data.scoreConfigs || [],
    checks: data.checks || [],
    alerts: data.alerts || [],
    dataIntegrityIssues: data.dataIntegrityIssues || [],
    entries: data.entries || [],
    entryPool: data.entryPool || data.entries || [],
    rounds: data.rounds || [],
    resultDrafts: data.resultDrafts || [],
    awardRules: data.awardRules || [],
    awardResults: data.awardResults || [],
    sponsors: data.sponsors || [],
    editableScopes: data.editableScopes || {},
    entriesSummary: data.entriesSummary || { total: 0, pendingPayment: 0, registered: 0, stored: 0, canceled: 0, resultPublished: 0 },
    progressSummary: data.progressSummary || { finalized: 0, total: 0, advanced: 0, commentWarnings: 0 },
    resultSetup: data.resultSetup || { awardsReady: false, published: false, championReady: false },
  }
}

function resetSponsorForm() {
  sponsorForm.splice(0, sponsorForm.length, ...(competition.value?.sponsors || []).map((item, index) => ({
    ...item,
    localId: item.id ? `sponsor-${item.id}` : `sponsor-new-${index}`,
    tierLabel: item.tierLabel || '',
    sponsorName: item.sponsorName || '',
    logoAssetId: item.logoAssetId || null,
    logoUrl: item.logoUrl || '',
    sortOrder: Number(item.sortOrder ?? index),
    featured: Boolean(item.featured),
    enabled: item.enabled !== false,
    uploading: false,
  })))
}

function serializeBaseForm() {
  const { refundApprovalMode, ...rest } = baseForm
  return JSON.stringify(rest)
}

function resetForms() {
  const logistics = competition.value.logistics || {}
  const hasEarlyBird = (competition.value.earlyBirdFee !== null && competition.value.earlyBirdFee !== undefined)
    || Boolean(competition.value.earlyBirdDeadline)
  Object.assign(baseForm, {
    name: competition.value.name || '',
    code: competition.value.code || '',
    competitionDate: toInputDate(competition.value.competitionDate || competition.value.date),
    brewType: competition.value.brewType || 'COMMERCIAL',
    registrationStart: toInputDateTime(competition.value.registrationStart),
    registrationDeadline: toInputDateTime(competition.value.registrationDeadline),
    entryFee: competition.value.entryFee ?? 0,
    earlyBirdEnabled: hasEarlyBird,
    earlyBirdFee: competition.value.earlyBirdFee ?? '',
    earlyBirdDeadline: toInputDateTime(competition.value.earlyBirdDeadline),
    tierPricingEnabled: Boolean(competition.value.tierPricingEnabled),
    firstEntryFree: Boolean(competition.value.firstEntryFree),
    buyGiftEnabled: Number(competition.value.buyQuantity) > 0,
    buyQuantity: competition.value.buyQuantity || '',
    giftQuantity: competition.value.giftQuantity || '',
    feeTiers: (competition.value.feeTiers?.length ? competition.value.feeTiers : [{ startQuantity: 3, price: '' }]).map((tier) => ({
      id: tier.id,
      startQuantity: tier.startQuantity,
      price: tier.price ?? (tier.discountRate != null
        ? Number((Number(competition.value.entryFee || 0) * Number(tier.discountRate)).toFixed(2))
        : ''),
    })),
    refundApprovalMode: competition.value.refundApprovalMode || 'AUTO_APPROVE',
    description: competition.value.description || '',
    rulesUrl: competition.value.rulesUrl || '',
    deliveryMethod: logistics.deliveryMethod || 'BOTH',
    sampleArrivalStart: toInputDateTime(logistics.sampleArrivalStart),
    sampleArrivalDeadline: toInputDateTime(logistics.sampleArrivalDeadline),
    sampleQuantityNote: logistics.sampleQuantityNote || '',
    deliveryRecipient: logistics.deliveryRecipient || '',
    deliveryPhone: logistics.deliveryPhone || '',
    deliveryAddress: logistics.deliveryAddress || '',
    deliveryNote: logistics.deliveryNote || '',
    logisticsVisibility: logistics.logisticsVisibility || 'PAYMENT_CONFIRMED',
  })
  resetSponsorForm()
  selectedStyleLibraryVersion.value = competition.value.styleLibraryVersion || ''
  categoryForm.splice(0, categoryForm.length, ...competition.value.categories.map((item) => (
    createCategoryItem(item.name, item.styleNames)
  )))
  entryFieldForm.splice(0, entryFieldForm.length, ...competition.value.entryFields.map((item, index) => ({
    ...item,
    localId: item.id || `field-${index}`,
  })))
  const sourceJudgeTables = competition.value.judgeTables.length
    ? competition.value.judgeTables
    : [{ tableName: 'A桌', captainCount: 0, professionalCount: 0, crossCount: 0 }]
  judgeTableForm.splice(0, judgeTableForm.length, ...sourceJudgeTables.map((item, index) => ({
    ...item,
    localId: item.id || `table-${index}`,
  })))
  const persistedAssignments = judgeTableForm.flatMap((table) => (table.assignments || []).map((assignment) => ({
    localId: `assignment-${assignment.id || `${table.localId}-${assignment.judgePublicId}`}`,
    tableLocalId: table.localId,
    tableId: table.id,
    judgePublicId: assignment.judgePublicId,
    judgeName: assignment.judgeName,
    qualification: assignment.qualification,
    role: assignment.role,
  })))
  judgeAssignmentForm.splice(0, judgeAssignmentForm.length, ...persistedAssignments)
  selectedTableLocalId.value = judgeTableForm[0]?.localId || null
  const sourceScoreConfigs = competition.value.scoreConfigs.length ? competition.value.scoreConfigs : defaultScoreConfigs().map((item) => ({
    categoryId: 0,
    judgeRoleType: item.role,
    dimensions: item.dimensions,
  }))
  scoreConfigForm.splice(0, scoreConfigForm.length, ...sourceScoreConfigs.map((item) => buildScoreConfigCard(item)))
  if (!scoreConfigForm.some((config) => Number(config.categoryId || 0) === Number(selectedScoreScopeId.value || 0))) {
    selectedScoreScopeId.value = 0
  }
  newScoreScopeCategoryId.value = null
  baseFormBaseline.value = serializeBaseForm()
}

function applyRoundState(preferredRoundId = activeRoundId.value, options = {}) {
  entryPagination.page = 1
  roundEntryPool.value = (competition.value?.entryPool || competition.value?.entries || [])
    .map((entry) => ({
      ...entry,
      categoryId: entry.categoryId ?? null,
      breweryId: entry.breweryId ?? null,
      name: entry.name || '',
      breweryCompanyName: entry.breweryCompanyName || '',
      shortCode: entry.shortCode || '-',
      categoryName: entry.categoryName || entry.category || '-',
      style: entry.style || '未填写',
      paymentStatus: entry.paymentStatus || 'UNPAID',
      refundStatus: entry.refundStatus || '',
      refundReason: entry.refundReason || '',
      refundRequestedAt: entry.refundRequestedAt || '',
      refundProcessedAt: entry.refundProcessedAt || '',
      deliveryStatus: entry.deliveryStatus || 'NOT_SUBMITTED',
      carrier: entry.carrier || '',
      trackingNo: entry.trackingNo || '',
      canConfirmPayment: Boolean(entry.canConfirmPayment),
      canMarkStored: Boolean(entry.canMarkStored),
      canCancel: Boolean(entry.canCancel),
      stored: Boolean(entry.stored),
      advanced: Boolean(entry.advanced),
      sourceTable: entry.sourceTable || '',
      sourceResult: entry.sourceResult || '',
    }))
    .sort(compareEntryDisplayPriority)
  rounds.value = (competition.value?.rounds || []).map((round) => ({
    ...round,
    tables: (round.tables || []).map((table) => ({
      ...table,
      categoryId: table.categoryId ?? null,
      categoryMode: table.categoryMode || (table.categoryId != null ? 'CATEGORY' : 'EMPTY'),
      categoryName: table.categoryName || '',
      entryUuids: table.entryUuids || [],
      advancedEntryUuids: table.advancedEntryUuids || [],
      members: table.members || [],
      participantPublicIds: (table.members || [])
        .filter((member) => member.role !== 'CAPTAIN' && member.status !== 'REMOVED')
        .map((member) => member.judgePublicId)
        .filter(Boolean),
      rankings: table.rankings || buildEmptyRankings(Number(table.targetCount || 3), table.targetMode),
      categoryRankings: table.categoryRankings || [],
      categoryAdvanceTargets: table.categoryAdvanceTargets || [],
    })),
  }))
  rounds.value.forEach((round) => {
    const pool = getPoolEntriesForRound(round)
    round.tables.forEach((table) => syncRoundTableScope(table, pool, round))
  })
  if (!rounds.value.some((round) => round.roundNo === 1)) {
    syncFirstRoundDraftTables()
  } else {
    firstRoundDraft.tables.splice(0)
  }
  const preferred = rounds.value.find((round) => round.id === preferredRoundId)
  const current = preferred || competition.value?.currentRound || rounds.value[rounds.value.length - 1] || rounds.value[0] || firstRoundDraft
  activeRoundId.value = current?.id || firstRoundDraft.id
  selectedRoundTableId.value = current?.tables?.some((table) => table.id === options.preferredTableId)
    ? options.preferredTableId
    : current?.tables?.[0]?.id || ''
  if (!options.keepEntrySelection) selectedEntryUuids.value = []
}

function syncFirstRoundDraftTables() {
  const previousByName = new Map(firstRoundDraft.tables.map((table) => [table.name, table]))
  const previousById = new Map(firstRoundDraft.tables.map((table) => [table.id, table]))
  const storedPool = roundEntryPool.value.filter((entry) => entry.stored)
  const storedUuids = new Set(storedPool.map((entry) => entry.uuid))
  const tables = judgeTableForm
    .filter((table) => table.tableName?.trim())
    .map((table, index) => {
      const id = `draft-table-${table.localId}`
      const previous = previousByName.get(table.tableName) || previousById.get(id) || firstRoundDraft.tables[index] || {}
      const captain = assignmentsForTable(table, 'CAPTAIN')[0]
      const members = assignmentsForTable(table)
        .filter((assignment) => assignment.role !== 'CAPTAIN' && assignment.judgePublicId !== captain?.judgePublicId)
        .map((assignment) => {
          const judge = getJudge(assignment.judgePublicId)
          return {
            judgePublicId: assignment.judgePublicId,
            name: judge?.name || '',
            role: assignment.role,
            roleLabel: roleLabels[assignment.role] || assignment.role,
            systemTaskRequired: true,
          }
        })
      const draftTable = {
        id,
        name: table.tableName.trim(),
        captainPublicId: captain?.judgePublicId || '',
        members: [
          ...(captain?.judgePublicId ? [{
            judgePublicId: captain.judgePublicId,
            name: getJudge(captain.judgePublicId)?.name || '',
            role: 'CAPTAIN',
            roleLabel: '桌长',
            systemTaskRequired: true,
          }] : []),
          ...members,
        ],
        participantPublicIds: members.map((member) => member.judgePublicId),
        categoryId: previous.categoryId ?? null,
        categoryMode: previous.categoryMode || 'EMPTY',
        categoryName: previous.categoryName || '',
        targetCount: Number(previous.targetCount ?? 3),
        categoryAdvanceTargets: previous.categoryAdvanceTargets || [],
        targetMode: 'ADVANCE_COUNT',
        sortOrder: index,
        entryUuids: (previous.entryUuids || []).filter((uuid) => storedUuids.has(uuid)),
        rankings: previous.rankings || buildEmptyRankings(Number(previous.targetCount || 3), 'ADVANCE_COUNT'),
      }
      syncRoundTableScope(draftTable, storedPool, firstRoundDraft)
      return draftTable
    })
  firstRoundDraft.tables.splice(0, firstRoundDraft.tables.length, ...tables)
  if (!rounds.value.length || activeRoundId.value === firstRoundDraft.id) {
    activeRoundId.value = firstRoundDraft.id
    if (!tables.some((table) => table.id === selectedRoundTableId.value)) {
      selectedRoundTableId.value = tables[0]?.id || ''
    }
  }
}

function entryLatestProgress(entry) {
  if (!entry) return { label: '-', tone: 'muted' }
  const refundProgress = entryRefundProgress(entry)
  if (refundProgress) return refundProgress
  if (entry.status === 'CANCELED') return { label: entryStatusLabels.CANCELED, tone: 'muted' }
  if (entry.status === 'RESULT_PUBLISHED' || resultsPublished.value) return { label: entryStatusLabels.RESULT_PUBLISHED, tone: 'success' }
  const award = getEntryAward(entry.uuid)
  if (award) return { label: award, tone: 'success' }
  const path = getLatestEntryPathText(entry.uuid)
  if (path !== '-') return { label: path, tone: 'active' }
  if (entry.deliveryStatus === 'RECEIVED' || entry.status === 'STORED' || entry.stored) return { label: '已入库', tone: 'active' }
  if (entry.deliveryStatus === 'SUBMITTED') return { label: '已提交送样', tone: 'active' }
  if (entry.paymentStatus === 'PAID' || entry.status === 'REGISTERED') return { label: '已支付', tone: 'active' }
  if (entry.status === 'PENDING_PAYMENT' || entry.paymentStatus === 'UNPAID') return { label: '待支付', tone: 'warning' }
  return { label: entryStatusLabels[entry.status] || entry.status || '-', tone: 'muted' }
}

function entryRefundProgress(entry) {
  const status = entry?.refundStatus
  if (!status) return null
  const progress = {
    REQUESTED: { label: '待退款审核', tone: 'warning' },
    APPROVED: { label: '退款处理中', tone: 'warning' },
    PROCESSING: { label: '已登记打款', tone: 'warning' },
    SUCCESS: { label: '已退款', tone: 'muted' },
    FAILED: { label: '退款失败', tone: 'warning' },
    REJECTED: { label: '退款已驳回', tone: 'muted' },
  }
  return progress[status] || { label: status, tone: 'muted' }
}

function hasRefundPriority(entry) {
  return ['REQUESTED', 'FAILED'].includes(entry?.refundStatus)
}

function isRefundedEntry(entry) {
  return entry?.refundStatus === 'SUCCESS' || entry?.paymentStatus === 'REFUNDED'
}

function canMarkEntryStored(entry) {
  return entry?.status === 'REGISTERED'
    && !['REQUESTED', 'APPROVED', 'PROCESSING'].includes(entry?.refundStatus)
}

function compareEntryDisplayPriority(left, right) {
  const priorityDelta = entryDisplayPriority(left) - entryDisplayPriority(right)
  if (priorityDelta !== 0) return priorityDelta
  return Number(right?.id || 0) - Number(left?.id || 0)
}

function entryDisplayPriority(entry) {
  if (hasRefundPriority(entry)) return 0
  if (isRefundedEntry(entry)) return 2
  return 1
}

function getEntryPathText(uuid) {
  const path = getEntryPath(uuid)
  return path === '-' ? '未分配' : path
}

function getLatestEntryPathText(uuid) {
  const path = getEntryPath(uuid)
  if (path === '-') return '-'
  const parts = path.split(' -> ').map((item) => item.trim()).filter(Boolean)
  return parts.at(-1) || path
}

async function loadStyleLibraries() {
  const competitionKey = currentCompetitionKey()
  if (!competitionKey || loadedSectionCompetitionIds.styleLibraries === competitionKey) return
  try {
    const data = await fetchEnabledStyleLibraries()
    styleLibraryOptions.value = normalizeStyleLibraries(data)
    loadedSectionCompetitionIds.styleLibraries = competitionKey
  } catch {
    styleLibraryOptions.value = normalizeStyleLibraries(fallbackStyleLibraries)
  }
}

async function ensureFirstRoundDraft(options = {}) {
  const existingRound = rounds.value.find((round) => Number(round.roundNo) === 1)
  if (existingRound) {
    if (activeRoundId.value === firstRoundDraft.id || options.activate) {
      applyRoundState(existingRound.id, { keepEntrySelection: true })
    }
    return existingRound
  }
  syncFirstRoundDraftTables()
  if (!options.allowIncomplete) {
    if (validationIssues.value.length) {
      if (!options.silent) ElMessage.warning(`还有 ${validationIssues.value.length} 项评审配置需要处理`)
      return null
    }
    if (roundValidationIssues.value.length) {
      if (!options.silent) ElMessage.warning(roundValidationIssues.value[0])
      return null
    }
  }
  if (!firstRoundDraft.tables.length) {
    if (!options.silent) ElMessage.warning('请先创建至少 1 张评审桌')
    return null
  }
  const payload = buildRoundAllocationPayload(firstRoundDraft)
  if (canEditBaseJudgeTables.value) {
    const saved = await saveJudgeDraft({ silent: true, allowIncomplete: Boolean(options.allowIncomplete) })
    if (!saved) return null
  }
  const detail = await createFirstRound(competition.value.id, {
    allocationStrategy: 'EVEN_SPLIT',
    defaultTargetCount: 3,
    tables: payload.tables,
  })
  const preferredMode = options.preferredMode || allocationMode.value
  clearRoundAllocationDirty(competition.value.id, firstRoundDraft.id)
  competition.value = normalizeDetail(detail)
  resetForms()
  const createdRound = competition.value.rounds?.find((round) => Number(round.roundNo) === 1)
  applyRoundState(createdRound?.id, { keepEntrySelection: true })
  activeTab.value = 'judges'
  allocationMode.value = preferredMode
  if (!options.silent) ElMessage.success('首轮草稿已保存，可以继续调整分桌')
  return rounds.value.find((round) => Number(round.roundNo) === 1) || createdRound || null
}

async function generateFirstRoundFromJudges() {
  clearRoundTableNameAutoSave()
  await enqueueAllocationSave(() => ensureFirstRoundDraft({ preferredMode: 'entries' }))
}

function resolveRegistrationWindowInfo() {
  const status = competition.value?.status
  const now = Date.now()
  const deadline = parseDateTime(competition.value?.registrationDeadline)
  if (status === 'DRAFT') return { label: '未发布', tone: 'neutral', detail: '开放报名后厂牌可立即提交' }
  if (status === 'REGISTRATION_OPEN') {
    if (deadline && now > deadline) return { label: '已过截止', tone: 'warning', detail: '已到报名截止时间，请结束报名' }
    return { label: '报名中', tone: 'success', detail: deadline ? `将于 ${formatDateTime(competition.value.registrationDeadline)} 自动截止` : '正在接受报名' }
  }
  if (status === 'REGISTRATION_CLOSED') return { label: '已截止', tone: 'warning', detail: '可进入评审准备' }
  return { label: '报名关闭', tone: 'neutral', detail: '报名窗口已结束' }
}

function buildHeaderMetaItems() {
  if (!competition.value) return []
  const status = competition.value.status
  const items = []
  const deadline = competition.value.registrationDeadline
  const date = competition.value.date || competition.value.competitionDate

  if (isTenantCompetition.value && competition.value.organizerName) {
    items.push({ key: 'organizer', label: `主办方 ${competition.value.organizerName}` })
  }

  if (status === 'REGISTRATION_OPEN') {
    items.push({ key: 'registrationDeadline', label: deadline ? `报名截止 ${formatDateTime(deadline)}` : '报名截止待设置' })
  } else if (status === 'DRAFT') {
    items.push({ key: 'registrationWindow', label: '报名未发布' })
  } else if (status === 'REGISTRATION_CLOSED') {
    items.push({ key: 'registrationWindow', label: '报名已截止' })
  }

  if (currentRound.value && !currentRound.value.isPreparationDraft) {
    items.push({ key: 'currentRound', label: currentRound.value.name })
  }

  if (date) {
    items.push({ key: 'competitionDate', label: `比赛日 ${formatDate(date)}` })
  }

  return items
}

function parseDateTime(value) {
  if (!value) return null
  const time = new Date(value).getTime()
  return Number.isNaN(time) ? null : time
}

function toInputDate(value) {
  return value ? String(value).slice(0, 10) : ''
}

function toInputDateTime(value) {
  if (!value) return ''
  return String(value).replace(' ', 'T').slice(0, 16)
}

function toBackendDateTime(value) {
  if (!value) return null
  return value.length === 16 ? `${value}:00` : value
}

function isValidHttpUrl(value) {
  return /^https?:\/\//i.test(String(value || '').trim())
}

function toChineseNumber(value) {
  const digits = ['', '一', '二', '三', '四', '五', '六', '七', '八', '九']
  const number = Number(value)
  if (!Number.isFinite(number) || number <= 0) return String(value)
  if (number < 10) return digits[number]
  if (number === 10) return '十'
  if (number < 20) return `十${digits[number % 10]}`
  if (number < 100) return `${digits[Math.floor(number / 10)]}十${digits[number % 10]}`
  return String(number)
}

function resolveStagePrimaryAction() {
  if (!competition.value) return { text: '加载中', enabled: false, action: 'noop' }
  if (competition.value.status === 'DRAFT') {
    return {
      text: '发布报名',
      enabled: !beerCoinBlockReason.value,
      disabledReason: beerCoinBlockReason.value,
      action: 'publishRegistration',
    }
  }
  if (competition.value.status === 'REGISTRATION_OPEN') {
    return { text: '截止报名', enabled: true, action: 'closeRegistration' }
  }
  if (competition.value.status === 'REGISTRATION_CLOSED') {
    return {
      text: '完成样品入库核对，进入评审准备中',
      enabled: !beerCoinBlockReason.value,
      disabledReason: beerCoinBlockReason.value,
      action: 'prepareJudging',
    }
  }
  if (competition.value.status === 'JUDGING_PREP' && !rounds.value.length) {
    return {
      text: '安排首轮',
      enabled: !beerCoinBlockReason.value,
      disabledReason: beerCoinBlockReason.value,
      action: 'goToRoundAllocation',
    }
  }
  if (canLockCurrentDraftSourceRound.value) {
    return { text: '确认锁定上一轮', enabled: true, action: 'lockSourceRound' }
  }
  if (currentRound.value?.status === 'DRAFT') {
    return {
      text: currentRound.value.type === 'RANKING' ? '发布给桌长和参与评审' : '发布当前轮次',
      enabled: canPublishCurrentRound.value,
      disabledReason: roundPublishActionTitle.value,
      action: 'publishCurrentRound',
    }
  }
  if (currentRound.value?.status === 'SUBMITTED') {
    return { text: currentRound.value.type === 'SCORE' ? '确认首轮并锁定' : '确认排序并锁定', enabled: true, action: 'lockCurrentRound' }
  }
  if (currentRound.value?.status === 'LOCKED' && currentRoundIsTerminal.value) {
    return { text: '去确认结果', enabled: true, action: 'goToResults' }
  }
  if (canCreateNextRound.value) {
    return { text: createNextRoundButtonText.value, enabled: true, action: 'createNextRound' }
  }
  return { text: '打开投屏看板', enabled: true, action: 'openLiveDashboard' }
}

function resolveStageSecondaryActions() {
  const actions = [
    { key: 'rounds', label: '进入轮次编排', handler: () => handleDetailTabChange('rounds') },
    { key: 'export', label: '导出数据', handler: () => downloadScoringData() },
  ]
  if (competition.value?.status === 'REGISTRATION_CLOSED') {
    actions.push({
      key: 'reopenRegistration',
      label: '重新开放报名',
      handler: () => reopenRegistrationAction(),
    })
  }
  if (canReturnToSampleCheck.value) {
    actions.push({
      key: 'returnToSampleCheck',
      label: '退回样品入库核对',
      handler: () => returnToSampleCheckAction(),
    })
  }
  if (competition.value?.status !== 'ARCHIVED') {
    actions.push({
      key: 'delete',
      label: competition.value?.status === 'DRAFT' ? '删除/归档草稿' : '归档比赛',
      danger: true,
      handler: () => handleDeleteCompetition(),
    })
  }
  return actions
}

function buildOverviewActionItems() {
  const issues = []
  if (hasDataIssues.value) {
    return competition.value.dataIntegrityIssues.map((text, index) => ({ key: `data-${index}`, level: 'danger', text, targetTab: 'overview' }))
  }
  if (roundValidationIssues.value.length) {
    issues.push(...roundValidationIssues.value.slice(0, 3).map((text, index) => ({ key: `round-${index}`, level: 'warning', text, targetTab: 'rounds' })))
  }
  if (roundUnassignedCount.value > 0) {
    const terminal = isTerminalRound(currentRound.value)
    issues.push({
      key: 'round-unassigned',
      level: 'warning',
      text: terminal
        ? `决赛轮有 ${championOmittedEntries.value.length} 款组别冠军未纳入：${championOmittedText.value}。发布后这些酒款不参与总冠军评选`
        : `还有 ${roundUnassignedCount.value} 款已入库酒款未分桌，发布本轮时不会包含这些酒款`,
      targetTab: 'rounds',
    })
  }
  if (competition.value?.entriesSummary?.pendingPayment > 0) {
    issues.push({ key: 'payment', level: 'warning', text: `还有 ${competition.value.entriesSummary.pendingPayment} 款酒等待支付`, targetTab: 'entries' })
  }
  return issues
}

function buildFutureStageTasks() {
  const feedbackOnly = isFeedbackOnlyCompetition.value
  const storedCount = Number(competition.value?.entriesSummary?.stored || 0)
  const tasks = [
    {
      key: 'storedEntries',
      label: '样品入库',
      targetTab: 'entries',
      detail: '已入库酒款将进入评审编排',
      state: storedCount > 0 ? 'done' : 'pending',
      statusText: storedCount > 0 ? `已核对 ${storedCount} 款` : '待入库',
    },
  ]
  rounds.value.forEach((round) => {
    tasks.push({
      key: `${round.id}-setup`,
      label: `${round.name}编排`,
      targetTab: 'rounds',
      roundId: round.id,
      detail: round.type === 'SCORE'
        ? (feedbackOnly ? '确认桌次、酒款和诊断任务' : '确认桌次、酒款和晋级数量')
        : '确认桌长、酒款和排序名额',
      state: round.status === 'LOCKED' ? 'done' : 'pending',
      statusText: roundStatusLabels[round.status] || round.status,
    })
    tasks.push({
      key: `${round.id}-work`,
      label: round.type === 'SCORE' ? `${round.name}评审` : `${round.name}排序`,
      targetTab: 'rounds',
      roundId: round.id,
      detail: round.type === 'SCORE' ? '评审评分与桌长汇总' : '桌长提交排序后再确认锁定',
      state: round.status === 'LOCKED' ? 'done' : 'pending',
      statusText: round.status === 'LOCKED' ? '已完成' : '待处理',
    })
  })
  if (canCreateNextRound.value) {
    const lastRound = rounds.value[rounds.value.length - 1]
    const creatingFinal = isMedalRound(lastRound)
    const earlyDraft = createNextRoundIsEarlyDraft.value
    const submittedTableCount = (lastRound?.tables || []).filter((table) => ['SUBMITTED', 'LOCKED'].includes(table.status)).length
    const sourceTableCount = lastRound?.tables?.length || 0
    tasks.push({
      key: 'createNextRound',
      label: earlyDraft ? `提前创建${nextRoundName.value}草稿` : `创建${nextRoundName.value}`,
      targetTab: 'rounds',
      detail: creatingFinal
        ? '使用各组最高奖项创建决赛桌'
        : (earlyDraft ? '先安排下一轮桌次和人员，每桌确认后自动加入候选酒款' : '使用晋级酒款创建排序草稿'),
      state: 'pending',
      statusText: creatingFinal ? '总冠军 1 名' : (earlyDraft ? `已确认 ${submittedTableCount}/${sourceTableCount} 桌` : `${createRoundCandidatePool.value.length} 款`),
      action: 'createNextRound',
    })
  }
  tasks.push({
    key: 'resultSetup',
    label: feedbackOnly ? '诊断发布' : '奖项确认',
    targetTab: 'results',
    detail: feedbackOnly ? '发布评分和桌长综合诊断' : '确认组别奖项和发布反馈',
    state: resultChecks.value.every((item) => item.done) ? 'done' : 'pending',
    statusText: resultChecks.value.every((item) => item.done) ? '可发布' : '待确认',
  })
  return tasks
}

async function handleFutureTask(task) {
  if (task.action === 'createNextRound') {
    openCreateRoundDialog()
    return
  }
  if (task.roundId && !(await selectRound(task.roundId))) return
  handleDetailTabChange(task.targetTab)
}

async function selectRound(roundId) {
  if (roundId === activeRoundId.value) return true
  if (activeTab.value === 'judges' || isCurrentRoundAllocationDirty()) {
    const saved = await autoSaveAllocationDraft(allocationMode.value)
    if (!saved) return false
  }
  activeRoundId.value = roundId
  const round = rounds.value.find((item) => item.id === roundId) || (roundId === firstRoundDraft.id ? firstRoundDraft : null)
  selectedRoundTableId.value = round?.tables[0]?.id || ''
  selectedEntryUuids.value = []
  closeEntryAutoAssignDialog()
  return true
}

function ensureActiveTabAvailable() {
  if (!competition.value) return
  const tab = detailTabs.value.find((item) => item.key === activeTab.value)
  if (!tab || !tab.enabled) {
    activeTab.value = 'overview'
  }
}

function resolveDetailTabDisabledReason(tabKey) {
  if (!competition.value) return ''
  const status = competition.value.status
  const hasEntries = Number(competition.value.entriesSummary?.total || 0) > 0
  const hasFeedback = feedbackReviewEntries.value.length > 0
  const hasAwards = awardDrafts.value.length > 0

  if (tabKey === 'overview' || tabKey === 'baseInfo' || tabKey === 'entryConfig' || tabKey === 'score') {
    return ''
  }
  if (tabKey === 'entries') {
    return status === 'DRAFT' ? '报名发布后才会产生参赛酒款，草稿阶段先完成报名配置' : ''
  }
  if (tabKey === 'judges') {
    if (status === 'DRAFT') return '草稿阶段先完成报名配置并发布报名，避免提前分配不存在或未确认的酒款'
    return ''
  }
  if (tabKey === 'rounds') {
    if (status === 'DRAFT') return '草稿阶段不能编排正式轮次，请先发布报名'
    if (status === 'REGISTRATION_CLOSED' && !hasEntries) return '当前还没有参赛酒款，无法编排轮次'
    return ''
  }
  if (tabKey === 'feedback') {
    if (!['JUDGING', 'RESULT_CONFIRMING', 'PUBLISHED', 'ARCHIVED'].includes(status) && !hasFeedback) {
      return '评审开始并产生评分反馈后才能查看评价'
    }
    return ''
  }
  if (tabKey === 'performance') {
    if (!['JUDGING', 'RESULT_CONFIRMING', 'PUBLISHED', 'ARCHIVED'].includes(status)) {
      return '评审开始后才能查看评审表现'
    }
    return ''
  }
  if (tabKey === 'results') {
    if (isFeedbackOnlyCompetition.value) {
      if (['PUBLISHED', 'ARCHIVED'].includes(status) || finalRoundLocked.value || canPublishResults.value) return ''
      return '首轮锁定后才能发布诊断结果'
    }
    if (!['RESULT_CONFIRMING', 'PUBLISHED', 'ARCHIVED'].includes(status) && !hasAwards) {
      return '结果发布需等评审轮次锁定并进入结果确认阶段'
    }
    return ''
  }
  return ''
}

async function handleDetailTabChange(nextTab) {
  if (nextTab === activeTab.value) return
  const disabledReason = resolveDetailTabDisabledReason(nextTab)
  if (disabledReason) {
    ElMessage.info(disabledReason)
    return
  }
  if (activeTab.value === 'judges' || isCurrentRoundAllocationDirty()) {
    const saved = await autoSaveAllocationDraft(allocationMode.value)
    if (!saved) return
  }
  activeTab.value = nextTab
}

async function handleAllocationModeChange(nextMode) {
  if (nextMode === allocationMode.value) return
  const saved = await autoSaveAllocationDraft(allocationMode.value)
  if (!saved) return
  allocationMode.value = nextMode
}

async function autoSaveAllocationDraft(mode = allocationMode.value) {
  if (!competition.value || !currentRound.value) return waitForAllocationSaveQueue()
  const formalRoundDirty = !currentRound.value.isPreparationDraft
    && isRoundAllocationDirty(competition.value.id, currentRound.value.id)
  if (mode !== 'judges' && mode !== 'entries' && !formalRoundDirty) return waitForAllocationSaveQueue()
  clearRoundTableNameAutoSave()
  const context = {
    competitionId: competition.value.id,
    roundId: currentRound.value.id,
    mode: mode === 'judges' ? 'judges' : 'entries',
  }
  if (!currentRound.value.isPreparationDraft && !isRoundAllocationDirty(context.competitionId, context.roundId)) {
    return waitForAllocationSaveQueue()
  }
  try {
    return await enqueueAllocationSave(() => drainDirtyTask(
      () => isRoundAllocationDirty(context.competitionId, context.roundId),
      () => saveAllocationDraftNow(context),
    ))
  } catch (error) {
    if (!error?.userNotified) ElMessage.error(error?.message || '草稿自动保存失败，请稍后重试')
    return false
  }
}

async function saveAllocationDraftNow(context) {
  if (String(competition.value?.id || '') !== String(context.competitionId || '')) return false
  const round = findAllocationRound(context.roundId)
  if (!round || round.status !== 'DRAFT') return true
  if (context.mode === 'judges') {
    if (!round.isPreparationDraft) return persistCurrentRoundAllocation({ competitionId: context.competitionId, roundId: context.roundId })
    if (canEditBaseJudgeTables.value) {
      syncFirstRoundDraftTables()
      await saveJudgeDraft({ silent: true, allowIncomplete: true })
      clearRoundAllocationDirty(context.competitionId, context.roundId)
    }
    return true
  }
  if (round.isPreparationDraft) {
    syncFirstRoundDraftTables()
    if (firstRoundDraft.tables.length) {
      await ensureFirstRoundDraft({ silent: true, allowIncomplete: true, preferredMode: allocationMode.value })
      clearRoundAllocationDirty(context.competitionId, context.roundId)
    }
    return true
  }
  return persistCurrentRoundAllocation({ competitionId: context.competitionId, roundId: context.roundId })
}

function enqueueAllocationSave(task) {
  return allocationSaveCoordinator.enqueue(task)
}

async function waitForAllocationSaveQueue() {
  return allocationSaveCoordinator.wait()
}

async function flushAllocationDraftBeforeNavigation() {
  if (activeTab.value !== 'judges' && !isCurrentRoundAllocationDirty()) return waitForAllocationSaveQueue()
  return autoSaveAllocationDraft(allocationMode.value)
}

function handleAllocationBeforeUnload(event) {
  if (!allocationDraftDirtyVersions.size && !allocationSavePendingCount) return
  event.preventDefault()
  event.returnValue = ''
}

function allocationRoundKey(competitionId, roundId) {
  return `${competitionId}:${roundId}`
}

function findAllocationRound(roundId) {
  return rounds.value.find((round) => String(round.id) === String(roundId))
    || (String(roundId) === String(firstRoundDraft.id) ? firstRoundDraft : null)
}

function isRoundAllocationDirty(competitionId, roundId) {
  return allocationDraftDirtyVersions.has(allocationRoundKey(competitionId, roundId))
}

function isCurrentRoundAllocationDirty() {
  return Boolean(competition.value?.id && currentRound.value?.id
    && isRoundAllocationDirty(competition.value.id, currentRound.value.id))
}

function markRoundAllocationDirty(options = {}) {
  const round = options.round || currentRound.value
  const competitionId = options.competitionId || competition.value?.id
  if (!competitionId || !round || round.status !== 'DRAFT') return
  const key = allocationRoundKey(competitionId, round.id)
  allocationDraftDirtyVersions.set(key, (allocationDraftDirtyVersions.get(key) || 0) + 1)
  if (options.schedule !== false) scheduleRoundTableNameAutoSave()
}

function clearRoundAllocationDirty(competitionId, roundId, version) {
  const key = allocationRoundKey(competitionId, roundId)
  if (version != null && allocationDraftDirtyVersions.get(key) !== version) return false
  allocationDraftDirtyVersions.delete(key)
  return true
}

async function publishRoundById(roundId) {
  if (!(await selectRound(roundId))) return
  publishCurrentRound()
}

function canSubmitRound(round) {
  if (!round || round.type !== 'RANKING') return false
  return round.tables.every((table) => table.targetMode === 'MEDALS'
    ? getFilledRankingCount(table) > 0
    : getFilledRankingCount(table) === Number(table.targetCount || 0))
}

function buildRoundReadinessChecks() {
  if (!currentRound.value) return []
  const tableCount = currentRoundTables.value.length
  const captainCount = currentRoundTables.value.filter((table) => table.captainPublicId).length
  const assignedEntryCount = currentRoundEntryCount.value
  const totalEntryCount = currentPoolEntries.value.length
  const unassignedCount = Math.max(totalEntryCount - assignedEntryCount, 0)
  const invalidTableCount = currentRoundTables.value.filter((table) => getRoundTableIssues(table).length).length
  const checks = [
    { label: '桌次', value: `${tableCount} 桌`, done: tableCount > 0 },
    { label: '桌长', value: `${captainCount} / ${tableCount}`, done: tableCount > 0 && captainCount === tableCount },
    { label: '酒款', value: `${assignedEntryCount} / ${totalEntryCount}`, done: totalEntryCount > 0 && assignedEntryCount === totalEntryCount },
    { label: '未分配', value: `${unassignedCount} 款`, done: unassignedCount === 0 },
    { label: currentRoundTargetLabel.value, value: currentRoundTargetDisplay.value, done: currentRoundTargetCount.value > 0 },
  ]
  if (invalidTableCount) checks.push({ label: '桌次问题', value: `${invalidTableCount} 桌`, done: false })
  return checks
}

function buildFirstRoundCompletionStatus() {
  const tables = currentRoundTables.value
  const tableCount = tables.length
  const entryCount = currentRoundEntryCount.value
  const advancedCount = tables.reduce((sum, table) => sum + Number(table.advancedCount || 0), 0)
  const base = { ready: false, hint: '等待首轮汇总完成', tableCount, entryCount, advancedCount }
  if (!currentRound.value || currentRound.value.roundNo !== 1 || currentRound.value.type !== 'SCORE' || currentRound.value.status !== 'PUBLISHED') return base
  if (!tableCount) return { ...base, hint: '还没有桌次' }
  if (!entryCount) return { ...base, hint: '还没有酒款' }
  const scoringPending = tables.filter((table) => normalizeProgress(table.judgeProgress) < 100).length
  if (scoringPending) return { ...base, hint: `${scoringPending} 桌还在评分` }
  const captainPending = tables.filter((table) => normalizeProgress(table.captainProgress) < 100).length
  if (captainPending) return { ...base, hint: `${captainPending} 桌还未汇总` }
  if (isFeedbackOnlyCompetition.value) return { ...base, ready: true, hint: '全部桌次已完成诊断' }
  const advancePending = tables.filter((table) => {
    const target = Number(table.targetCount || 0)
    return target <= 0 || Number(table.advancedCount || 0) > target
  }).length
  if (advancePending) return { ...base, hint: `${advancePending} 桌晋级数待核对` }
  return { ...base, ready: true, hint: '全部桌次已汇总' }
}

function buildCurrentRoundMetrics() {
  if (!currentRound.value) {
    return [
      { label: '桌数', value: '0' },
      { label: '酒款', value: '0' },
      { label: isFeedbackOnlyCompetition.value ? '诊断' : '晋级', value: '-' },
      { label: '问题', value: '-' },
    ]
  }
  if (currentRound.value.status === 'DRAFT') {
    const base = [
      { label: '桌数', value: currentRoundTables.value.length },
      { label: '酒款', value: `${currentRoundEntryCount.value} / ${currentPoolEntries.value.length}` },
    ]
    if (!isFeedbackOnlyCompetition.value) base.push({ label: currentRoundTargetLabel.value, value: currentRoundTargetDisplay.value })
    base.push({ label: '问题', value: roundValidationIssues.value.length })
    return base
  }
  if (currentRound.value.status === 'LOCKED') {
    const unlockedCount = currentRoundTables.value.filter((table) => table.status !== 'LOCKED').length
    if (isFeedbackOnlyCompetition.value) {
      return [
        { label: '诊断酒款', value: `${currentRoundEntryCount.value} 款` },
        { label: '诊断完成', value: `${feedbackFinalizedCount.value} / ${feedbackEntryCount.value}` },
        { label: '未锁定', value: `${unlockedCount} 桌` },
        { label: '结果', value: canPublishResults.value ? '可发布' : '已固定' },
      ]
    }
    if (currentRoundIsTerminal.value) {
      return [
        { label: '决赛桌', value: currentRoundTables.value.length },
        { label: '候选酒款', value: `${currentRoundEntryCount.value} 款` },
        { label: '总冠军', value: championConfirmed.value ? '已确认' : '待确认' },
        { label: '状态', value: '已锁定' },
      ]
    }
    return [
      { label: '晋级名单', value: `${advancedPool.value.length} 款` },
      { label: '下一轮', value: canCreateNextRound.value ? '可创建' : '待安排' },
      { label: '未锁定', value: `${unlockedCount} 桌` },
      { label: '结果', value: resultChecks.value.every((item) => item.done) ? '可发布' : '待确认' },
    ]
  }
  if (currentRound.value.type === 'RANKING') {
    const filled = currentRoundTables.value.reduce((sum, table) => sum + getFilledRankingCount(table), 0)
    if (currentRoundIsTerminal.value) {
      return [
        { label: '决赛桌', value: currentRoundTables.value.length },
        { label: '候选酒款', value: `${currentRoundEntryCount.value} 款` },
        { label: '总冠军', value: `${filled} / ${currentRoundTargetCount.value}` },
        { label: '状态', value: currentRound.value.status === 'SUBMITTED' ? '待确认' : currentRoundStatusText.value },
      ]
    }
    return [
      { label: '桌数', value: currentRoundTables.value.length },
      { label: '候选', value: `${currentRoundEntryCount.value} 款` },
      { label: '已选择', value: `${filled} / ${currentRoundTargetCount.value}` },
      { label: '问题', value: roundValidationIssues.value.length },
    ]
  }
  const reviewedEntryCounts = currentRoundTables.value.reduce((summary, table) => {
    const counts = getReviewedEntryProgressCounts(table)
    summary.done += counts.done
    summary.total += counts.total
    return summary
  }, { done: 0, total: 0 })
  const captainAverage = getAverageProgress(currentRoundTables.value.map((table) => table.captainProgress))
  return [
    { label: '桌数', value: currentRoundTables.value.length },
    { label: '已评数/总数', value: `${reviewedEntryCounts.done} / ${reviewedEntryCounts.total}` },
    { label: '桌长汇总', value: `${captainAverage}%` },
    { label: '待处理', value: roundValidationIssues.value.length },
  ]
}

function buildRoundPyramidNodes() {
  const terminalLocked = terminalRoundLocked.value
  const published = competition.value?.status === 'PUBLISHED'
  const nodes = [{
    key: 'result',
    kind: 'result',
    label: '结果',
    subtitle: '奖项确认',
    statusText: published ? '已发布' : (resultChecks.value.every((item) => item.done) ? '可发布' : '待完成'),
    summary: '',
    note: rounds.value.length ? '待轮次完成' : '完成轮次后进入',
    placeholderText: '结果',
    hint: published ? '结果已发布' : (terminalLocked ? '确认奖项并发布' : '完成决赛轮后确认结果'),
    tableChips: [],
    extraTableCount: 0,
    width: 48,
    state: published ? 'done' : (resultChecks.value.every((item) => item.done) ? 'done' : 'ghost'),
    active: activeTab.value === 'results',
    actionable: terminalLocked || resultChecks.value.some((item) => item.done) || awardDrafts.value.length > 0,
  }]

  if (rounds.value.length > 0 && canCreateNextRound.value) {
    const lastRound = rounds.value[rounds.value.length - 1]
    const creatingFinal = isMedalRound(lastRound)
    const earlyDraft = createNextRoundIsEarlyDraft.value
    const nextRoundCandidateText = earlyDraft && !advancedPool.value.length ? '等待上一轮确认' : `${advancedPool.value.length} 款晋级酒`
    nodes.push({
      key: 'next-round',
      kind: 'placeholder',
      label: creatingFinal ? '决赛轮' : nextRoundName.value,
      subtitle: creatingFinal ? '各组最高奖项' : nextRoundCandidateText,
      statusText: '可创建',
      summary: creatingFinal ? '总冠军 1 名' : nextRoundCandidateText,
      note: creatingFinal ? '点击创建决赛轮' : (earlyDraft ? `提前创建${nextRoundName.value}草稿` : `点击创建${nextRoundName.value}`),
      placeholderText: '创建',
      hint: creatingFinal ? '创建决赛轮' : (earlyDraft ? '先排桌次和人员' : `创建${nextRoundName.value}`),
      tableChips: [],
      extraTableCount: 0,
      width: 58,
      state: 'create',
      active: false,
      actionable: true,
    })
  }

  const maxRoundNo = Math.max(...rounds.value.map((round) => Number(round.roundNo || 1)), 1)
  rounds.value
    .slice()
    .reverse()
    .forEach((round) => {
      const tableChips = round.tables.slice(0, 6).map((table) => ({
        id: table.id,
        label: table.name,
        active: round.id === activeRoundId.value && table.id === selectedRoundTableId.value,
        previewLines: buildPyramidTablePreview(round, table),
      }))
      const roundNo = Number(round.roundNo || 1)
      const width = Math.min(100, 58 + Math.max(maxRoundNo - roundNo, 0) * 13 + (roundNo === 1 ? 14 : 0))
      nodes.push({
        key: round.id,
        kind: 'round',
        roundId: round.id,
        label: round.name,
        subtitle: round.type === 'SCORE' ? '评分制' : '选择排序',
        statusText: roundStatusLabels[round.status] || round.status,
        summary: getRoundNodeDetail(round),
        note: round.id === activeRoundId.value ? '当前轮次' : '',
        placeholderText: '',
        hint: getRoundNodeHint(round),
        tableChips,
        extraTableCount: Math.max(round.tables.length - tableChips.length, 0),
        width,
        state: round.status === 'LOCKED' ? 'done' : round.status === 'DRAFT' ? 'draft' : 'running',
        active: round.id === activeRoundId.value,
        actionable: true,
      })
    })

  if (!rounds.value.length) {
    nodes.push({
      key: 'first-round-empty',
      kind: 'empty',
      label: '首轮',
      subtitle: '分桌预排',
      statusText: '未创建',
      summary: '',
      note: '',
      placeholderText: '首轮',
      hint: '先在分桌分配中安排首轮',
      tableChips: [],
      extraTableCount: 0,
      width: 96,
      state: 'pending',
      active: false,
      actionable: false,
    })
  }

  return nodes
}

function areMedalAwardsConfirmedLocally() {
  return medalAwards.value
    .filter((award) => ['CONFIRMED', 'PUBLISHED'].includes(award.status))
    .some((award) => Number(award.rankNo) >= 1 && Number(award.rankNo) <= 3)
}

function getRoundNodeDetail(round) {
  const entryCount = countRoundEntries(round)
  const targetCount = countRoundTarget(round)
  if (isFeedbackOnlyCompetition.value && round.type === 'SCORE') return `${entryCount} 款`
  if (round.type === 'SCORE') return `${entryCount} 款 · 晋级 ${targetCount} 款`
  return `${entryCount} 款 · ${formatRoundNodeTargetDisplay(round)}`
}

function getRoundNodeHint(round) {
  if (isFeedbackOnlyCompetition.value && round.type === 'SCORE') return '评审评分，桌长填写诊断意见'
  if (round.type === 'SCORE') return '评审评分，桌长从本桌酒款中选择晋级'
  return '桌长从晋级酒款中选择并排序'
}

function buildRoundTableSummary(table) {
  const issues = getRoundTableIssues(table)
  const captainName = getJudge(table.captainPublicId)?.name || '未指定'
  const isRankingRound = currentRound.value?.type === 'RANKING'
  const progress = getRoundTableProgressSummary(currentRound.value, table)
  const groupProgress = isRankingRound ? resolveRankingGroupProgress(table) : null
  const filledCount = groupProgress ? groupProgress.filled : 0
  const statusText = issues[0]
    || progress.statusText
  return {
    id: table.id,
    name: table.name,
    entryCount: table.entryUuids.length,
    captainName,
    primaryProgressLabel: progress.primaryLabel,
    primaryProgress: progress.primaryValue,
    secondaryProgressLabel: progress.secondaryLabel,
    secondaryProgress: progress.secondaryValue,
    confirmationProgress: `${Number(table.confirmationConfirmedCount || 0)} / ${Number(table.confirmationRequiredCount || 0)}`,
    targetLabel: isFeedbackOnlyCompetition.value && !isRankingRound ? '诊断' : (isRankingRound ? resolveTableTargetLabel(table) : '晋级'),
    targetDisplay: isRankingRound && table.targetMode === 'CHAMPION'
      ? (filledCount ? '已选择' : '待选择')
      : (isFeedbackOnlyCompetition.value && !isRankingRound ? '首轮反馈' : (isRankingRound ? `${filledCount} / ${groupProgress.target}` : `${table.targetCount} 款`)),
    statusText,
    tone: issues.length ? 'warning' : table.status === 'LOCKED' ? 'done' : 'ok',
  }
}

function resolveTableTargetLabel(table) {
  if (table?.targetMode === 'MEDALS') return '奖项名额'
  if (table?.targetMode === 'CHAMPION') return '总冠军'
  return '晋级数量'
}

function formatTargetModeName(mode) {
  if (mode === 'MEDALS') return '组别金银铜轮'
  if (mode === 'CHAMPION') return '决赛轮'
  return '普通排序轮'
}

function buildChampionTargetOption() {
  return {
    value: 'CHAMPION',
    label: '决赛轮',
    description: '从进入决赛轮的各组金奖中选出 1 款全场总冠军',
    fixedTargetCount: 1,
    fixedTableCount: 1,
  }
}

function canUseChampionTargetForNextRound() {
  const sourceRound = rounds.value[rounds.value.length - 1]
  return canUseChampionTargetFromSource(sourceRound)
}

function canUseChampionTarget(round) {
  if (!round || round.type !== 'RANKING') return false
  const sourceRound = rounds.value.find((item) => item.id === round.sourceRoundId)
  return canUseChampionTargetFromSource(sourceRound)
}

function canUseChampionTargetFromSource(sourceRound) {
  if (competition.value?.status === 'RESULT_CONFIRMING') return true
  return hasRoundTargetMode(sourceRound, 'MEDALS')
}

function isChampionRound(round) {
  return hasRoundTargetMode(round, 'CHAMPION')
}

function isTerminalRound(round) {
  return isChampionRound(round)
}

function isMedalRound(round) {
  return hasRoundTargetMode(round, 'MEDALS')
}

function hasRoundTargetMode(round, mode) {
  return Boolean(round?.tables?.some((table) => table.targetMode === mode))
}

function getRoundTableProgressSummary(round, table) {
  if (!round) {
    return {
      primaryLabel: '已评数/总数',
      primaryValue: '-',
      secondaryLabel: '桌长汇总',
      secondaryValue: '-',
      statusText: '未开始',
    }
  }
  if (round.type === 'RANKING') {
    const groupProgress = resolveRankingGroupProgress(table)
    const filled = groupProgress.filled
    const target = groupProgress.target
    const submitted = ['SUBMITTED', 'LOCKED'].includes(table.status)
    const statusText = table.targetMode === 'MEDALS'
      ? (submitted ? '已提交' : (filled ? '已选择' : (roundStatusLabels[table.status] || '待排序')))
      : (filled >= target && target > 0 ? '已完成' : (roundStatusLabels[table.status] || '待排序'))
    return {
      primaryLabel: '候选',
      primaryValue: `${table.entryUuids.length} 款`,
      secondaryLabel: '已选',
      secondaryValue: `${filled} / ${target}`,
      statusText,
    }
  }
  const judgeProgress = normalizeProgress(table.judgeProgress)
  const captainProgress = normalizeProgress(table.captainProgress)
  const target = Number(table.targetCount || 0)
  let statusText = roundStatusLabels[table.status] || '已发布'
  if (table.status === 'LOCKED' || (captainProgress >= 100 && target > 0)) statusText = '已完成'
  else if (captainProgress > 0) statusText = '桌长汇总中'
  else if (judgeProgress >= 100) statusText = '待桌长汇总'
  else if (judgeProgress > 0) statusText = '评分中'
  return {
    primaryLabel: '已评数/总数',
    primaryValue: formatReviewedEntryProgress(table),
    secondaryLabel: '桌长汇总',
    secondaryValue: captainProgress >= 100 ? '已汇总' : '未汇总',
    statusText,
  }
}

function getReviewedEntryProgressCounts(table) {
  const entryUuids = new Set(table?.entryUuids || [])
  const reviewedEntryUuids = new Set()
  for (const judge of table?.judgeDetails || []) {
    for (const score of judge.entryScores || []) {
      if (score.scored && entryUuids.has(score.beerUuid)) reviewedEntryUuids.add(score.beerUuid)
    }
  }
  return { done: reviewedEntryUuids.size, total: entryUuids.size }
}

function formatReviewedEntryProgress(table) {
  const counts = getReviewedEntryProgressCounts(table)
  return `${counts.done} / ${counts.total}`
}

function openRoundTableScoreDetail(tableId) {
  roundScoreDetailTableId.value = tableId
  roundScoreDetailDialogOpen.value = true
}

async function ensureRoundEntryFeedback() {
  const competitionId = String(competition.value?.id || route.params.id || '')
  if (!competitionId) return []
  if (
    roundEntryInspectFeedbackCompetitionId.value === competitionId
    && roundEntryInspectFeedbackCache.value !== null
    && Date.now() - roundEntryInspectFeedbackLoadedAt.value < 60000
  ) {
    return roundEntryInspectFeedbackCache.value
  }
  try {
    roundEntryInspectFeedbackCache.value = (await fetchCompetitionFeedbackReview(competitionId)) || []
  } catch {
    roundEntryInspectFeedbackCache.value = []
  }
  roundEntryInspectFeedbackCompetitionId.value = competitionId
  roundEntryInspectFeedbackLoadedAt.value = Date.now()
  return roundEntryInspectFeedbackCache.value
}

function resolveRoundEntryAward(uuid) {
  const table = roundScoreDetailTable.value
  if (!table || !isRoundScoreDetailRanking.value) return null
  for (const group of table.categoryRankings || []) {
    const slot = (group.rankings || []).find((item) => item.uuid === uuid)
    if (slot) return { label: slot.label, groupName: group.categoryName || '' }
  }
  const slot = (table.rankings || []).find((item) => item.uuid === uuid)
  return slot ? { label: slot.label, groupName: table.categoryName || '' } : null
}

async function openRoundEntryInspect(uuid, options = {}) {
  if (!uuid) return
  const table = roundScoreDetailTable.value
  const meta = entryLookup.value.get(uuid) || {}
  const award = options.awardLabel
    ? { label: options.awardLabel, groupName: options.awardGroup || '' }
    : resolveRoundEntryAward(uuid)
  roundEntryInspectContext.value = {
    uuid,
    tableId: table?.id || '',
    roundName: currentRound.value?.name || '',
    tableName: table?.name || '',
    name: meta.name || '未命名酒款',
    shortCode: meta.shortCode || meta.labelCode || '',
    categoryName: meta.categoryName || '-',
    style: meta.style || '',
    advanced: Boolean(roundScoreDetailAdvancedEntries.value.find((entry) => entry.uuid === uuid)),
    awardLabel: award?.label || '',
    awardGroupName: award?.groupName || '',
    beerEntryId: meta.id || null,
  }
  roundEntryInspectDetail.value = null
  roundEntryInspectFeedback.value = null
  roundEntryInspectOpen.value = true
  roundEntryInspectLoading.value = true
  const requestToken = ++roundEntryInspectRequestToken
  try {
    const detailPromise = meta.id ? fetchAdminEntryDetail(meta.id).catch(() => null) : Promise.resolve(null)
    const [feedbackEntries, detail] = await Promise.all([ensureRoundEntryFeedback(), detailPromise])
    if (requestToken !== roundEntryInspectRequestToken) return
    const feedback = feedbackEntries.find((entry) => (
      entry.beerUuid === uuid
      && (!table?.id || String(entry.roundTableId) === String(table.id))
    )) || feedbackEntries.find((entry) => entry.beerUuid === uuid) || null
    const beerEntryId = meta.id || feedback?.beerEntryId || null
    roundEntryInspectFeedback.value = feedback
    roundEntryInspectContext.value = {
      ...roundEntryInspectContext.value,
      name: meta.name || feedback?.entryName || roundEntryInspectContext.value.name,
      shortCode: meta.shortCode || feedback?.shortCode || feedback?.labelCode || roundEntryInspectContext.value.shortCode,
      categoryName: meta.categoryName || feedback?.categoryName || roundEntryInspectContext.value.categoryName,
      style: meta.style || feedback?.style || roundEntryInspectContext.value.style,
      beerEntryId,
    }
    const fallbackDetail = detail || (beerEntryId && !meta.id
      ? await fetchAdminEntryDetail(beerEntryId).catch(() => null)
      : null)
    if (requestToken !== roundEntryInspectRequestToken) return
    roundEntryInspectDetail.value = fallbackDetail
  } catch {
    if (requestToken === roundEntryInspectRequestToken) ElMessage.error('酒款信息加载失败')
  } finally {
    if (requestToken === roundEntryInspectRequestToken) roundEntryInspectLoading.value = false
  }
}

function jumpToRoundEntryManagement() {
  const context = roundEntryInspectContext.value
  if (!context?.beerEntryId) {
    ElMessage.warning('暂无法获取该酒款的报名详情')
    return
  }
  roundEntryInspectOpen.value = false
  roundScoreDetailDialogOpen.value = false
  router.push({
    path: '/admin/entries',
    query: {
      competitionId: String(competition.value?.id || route.params.id || ''),
      entryId: String(context.beerEntryId),
      entryTab: 'profile',
    },
  })
}

function jumpToRoundEntryFeedbackReview() {
  const context = roundEntryInspectContext.value
  roundEntryInspectOpen.value = false
  roundScoreDetailDialogOpen.value = false
  pendingFeedbackEntryKey.value = roundEntryInspectFeedback.value
    ? feedbackEntryKey(roundEntryInspectFeedback.value)
    : `${context?.tableId || 'table'}-${context?.uuid || ''}`
  Object.assign(feedbackFilters, {
    keyword: context?.shortCode || context?.uuid || '',
    tableName: '全部',
    categoryName: '全部',
    judgeType: '全部',
    status: 'all',
    advanced: 'all',
  })
  activeTab.value = 'feedback'
}

function buildFallbackRoundScoreDetailJudges(table) {
  if (!table?.entryUuids?.length) return []
  const baseTable = judgeTableForm.find((item) => item.tableName === table.name)
  const assignments = baseTable
    ? judgeAssignmentForm.filter((assignment) => assignment.tableLocalId === baseTable.localId)
    : []
  return assignments.map((assignment) => {
    const judge = getJudge(assignment.judgePublicId)
    const entryScores = table.entryUuids.map((uuid) => ({
      beerUuid: uuid,
      scored: false,
      totalScore: null,
      submittedAt: null,
    }))
    return {
      judgePublicId: assignment.judgePublicId,
      judgeName: judge?.name || assignment.judgePublicId || '未知评审',
      role: assignment.role,
      roleLabel: roleLabels[assignment.role] || assignment.role,
      submittedCount: 0,
      totalCount: table.entryUuids.length,
      progress: 0,
      missingEntryUuids: [...table.entryUuids],
      entryScores,
    }
  })
}

function mergeCaptainIntoRoundScoreDetailJudges(table, judges) {
  if (!table?.captainPublicId) return judges
  const hasCaptain = judges.some((judge) => judge.judgePublicId === table.captainPublicId || judge.role === 'CAPTAIN')
  if (hasCaptain) return judges
  return [...judges, buildCaptainProgressFallback(table, judges)]
}

function buildCaptainProgressFallback(table, judges = []) {
  const judge = getJudge(table.captainPublicId)
  const submittedCount = resolveCaptainFallbackSubmittedCount(table, judges)
  const entryScores = (table.entryUuids || []).map((uuid, index) => ({
    beerUuid: uuid,
    scored: index < submittedCount,
    totalScore: null,
    submittedAt: null,
  }))
  return {
    judgePublicId: table.captainPublicId,
    judgeName: judge?.name || table.captainPublicId || '未指定桌长',
    role: 'CAPTAIN',
    roleLabel: roleLabels.CAPTAIN || '桌长',
    submittedCount,
    totalCount: entryScores.length,
    progress: calculateCountProgress(submittedCount, entryScores.length),
    missingEntryUuids: entryScores
      .filter((score) => !score.scored)
      .map((score) => score.beerUuid),
    entryScores,
  }
}

function resolveCaptainFallbackSubmittedCount(table, judges = []) {
  const entryCount = table?.entryUuids?.length || 0
  if (!entryCount) return 0
  const judgeCount = getRoundTableTaskJudgeCount(table)
  const total = entryCount * judgeCount
  if (!total) return 0
  const aggregateSubmitted = normalizeProgress(table?.judgeProgress) >= 100
    ? total
    : Math.min(total, Math.max(0, Math.round(total * normalizeProgress(table?.judgeProgress) / 100)))
  const knownSubmitted = judges.reduce((sum, judge) => sum + Number(judge.submittedCount || 0), 0)
  return Math.min(entryCount, Math.max(0, aggregateSubmitted - knownSubmitted))
}

function getRoundTableTaskJudgeCount(table) {
  if (!table) return 0
  if (table.judgeDetails?.length) {
    const taskJudgeIds = new Set(table.judgeDetails.map((judge) => judge.judgePublicId || `${judge.role}-${judge.judgeName}`))
    if (table.captainPublicId && !table.judgeDetails.some((judge) => judge.judgePublicId === table.captainPublicId || judge.role === 'CAPTAIN')) {
      taskJudgeIds.add(table.captainPublicId)
    }
    return taskJudgeIds.size
  }
  const ordinaryJudgeCount = Number(table.professionalCount || 0) + Number(table.crossCount || 0)
  return ordinaryJudgeCount + (table.captainPublicId ? 1 : 0)
}

function isCaptainDetailJudge(judge) {
  if (!judge) return false
  const captainPublicId = roundScoreDetailTable.value?.captainPublicId
  return judge.role === 'CAPTAIN' || (captainPublicId && judge.judgePublicId === captainPublicId)
}

function calculateCountProgress(submitted, total) {
  if (!total) return 0
  return Math.min(100, Math.max(0, Math.round(Number(submitted || 0) * 100 / total)))
}

function buildCountProgressFromPercent(progress, total) {
  const normalizedTotal = Math.max(0, Number(total || 0))
  const normalizedProgress = normalizeProgress(progress)
  const submitted = normalizedProgress >= 100
    ? normalizedTotal
    : Math.min(normalizedTotal, Math.max(0, Math.round(normalizedTotal * normalizedProgress / 100)))
  return {
    submitted,
    total: normalizedTotal,
    progress: calculateCountProgress(submitted, normalizedTotal),
    remaining: Math.max(0, normalizedTotal - submitted),
  }
}

function buildJudgeDetailTasks(judge) {
  const personalTotal = Number(judge.totalCount || 0)
  const personalSubmitted = Math.min(personalTotal, Math.max(0, Number(judge.submittedCount || 0)))
  const tasks = [{
    key: 'personal',
    label: '个人评分',
    submitted: personalSubmitted,
    total: personalTotal,
    progress: calculateCountProgress(personalSubmitted, personalTotal),
    remaining: Math.max(0, personalTotal - personalSubmitted),
  }]
  if (isCaptainDetailJudge(judge)) {
    const captainStats = roundScoreDetailCaptainStats.value
    tasks.push({
      key: 'consensus',
      label: '共识打分',
      ...captainStats.consensus,
    })
    if (!isFeedbackOnlyCompetition.value) tasks.push({
      key: 'advance',
      label: '选择晋级',
      ...captainStats.advance,
    })
  }
  return tasks.map((task) => ({
    ...task,
    statusText: task.remaining > 0 ? `剩余 ${task.remaining} 款` : '已完成',
  }))
}

function hasJudgeDetailPendingTasks(judge) {
  return buildJudgeDetailTasks(judge).some((task) => task.remaining > 0)
}

function buildPyramidTablePreview(round, table) {
  const progress = getRoundTableProgressSummary(round, table)
  const captainName = getJudge(table.captainPublicId)?.name || '未指定桌长'
  if (round?.type === 'RANKING') {
    return [
      `${table.entryUuids.length} 款 · ${captainName}`,
      `${progress.secondaryLabel} ${progress.secondaryValue}`,
      progress.statusText,
    ]
  }
  return [
    `${table.entryUuids.length} 款 · ${captainName}`,
    `${progress.primaryLabel} ${progress.primaryValue}`,
    `${progress.secondaryLabel} ${progress.secondaryValue}`,
  ]
}

function normalizeProgress(value) {
  const number = Number(value || 0)
  if (!Number.isFinite(number)) return 0
  return Math.max(0, Math.min(100, Math.round(number)))
}

function getAverageProgress(values) {
  const normalized = values.map((value) => normalizeProgress(value))
  if (!normalized.length) return 0
  return Math.round(normalized.reduce((sum, value) => sum + value, 0) / normalized.length)
}

function buildRoundTodoHint() {
  if (!currentRound.value) {
    return {
      tone: 'warning',
      title: '还没有轮次',
      detail: '先完成评审和酒款分配',
      action: '',
    }
  }
  if (currentRound.value.type === 'RANKING' && currentRound.value.status === 'DRAFT' && currentRound.value.sourceReady && !currentRound.value.sourceLocked && canLockCurrentDraftSourceRound.value) {
    return {
      tone: 'ready',
      title: `先锁定${currentDraftSourceRound.value?.name || '上一轮'}`,
      detail: '候选酒款已自动更新，锁定后即可发布本轮',
      action: 'lockSourceRound',
    }
  }
  if (currentRound.value.type === 'RANKING' && currentRound.value.status === 'DRAFT' && !currentRound.value.sourceReady) {
    const submittedCount = Number(currentRound.value.sourceSubmittedTableCount || 0)
    const tableCount = Number(currentRound.value.sourceTableCount || 0)
    const remainingCount = Math.max(0, tableCount - submittedCount)
    return {
      tone: 'warning',
      title: tableCount ? `已同步 ${submittedCount}/${tableCount} 桌` : '等待上一轮桌次确认',
      detail: remainingCount ? `还有 ${remainingCount} 桌待确认` : '每桌确认后，晋级酒款会自动进入本轮草稿',
      action: '',
    }
  }
  if (roundValidationIssues.value.length && currentRound.value.status === 'DRAFT') {
    if (currentRound.value.type === 'RANKING' && currentRound.value.sourceLocked && !currentRoundEntryCount.value) {
      return {
        tone: 'warning',
        title: '还没有分配酒款',
        detail: '先在分桌分配中加入酒款',
        action: 'goToRoundAllocation',
      }
    }
    return {
      tone: 'warning',
      title: '发布前需要处理',
      detail: roundValidationIssues.value[0],
      action: '',
    }
  }
  if (currentRound.value.status === 'DRAFT') {
    return {
      tone: canPublishCurrentRound.value ? 'ready' : 'warning',
      title: canPublishCurrentRound.value ? `${currentRound.value.name}可以发布` : '继续完善本轮配置',
      detail: canPublishCurrentRound.value ? `发布后，${currentRoundPublishTarget.value}会看到本轮任务` : roundNextStepText.value,
      action: '',
    }
  }
  if (currentRound.value.status === 'PUBLISHED') {
    return {
      tone: 'ready',
      title: currentRound.value.type === 'SCORE' ? '等待评审评分' : '等待桌长排序',
      detail: currentRound.value.type === 'SCORE'
        ? ''
        : '桌长提交排序后，再确认并锁定本轮结果',
      action: 'focusRoundProgress',
    }
  }
  if (currentRound.value.status === 'IN_PROGRESS') {
    return {
      tone: 'ready',
      title: '排序处理中',
      detail: '等待各桌完成选择和排序',
      action: 'focusRoundProgress',
    }
  }
  if (currentRound.value.status === 'SUBMITTED') {
    return {
      tone: 'ready',
      title: currentRoundIsTerminal.value ? '可以确认锁定' : (canCreateNextRound.value ? `可提前创建${nextRoundName.value}草稿` : '可以确认锁定'),
      detail: currentRoundIsTerminal.value
        ? '确认总冠军结果无误后锁定，锁定后确认奖项'
        : (canCreateNextRound.value ? '先排下一轮桌次和人员；晋级酒款等本轮锁定后同步' : '确认本轮结果无误后锁定'),
      action: !currentRoundIsTerminal.value && canCreateNextRound.value ? 'createNextRound' : '',
    }
  }
  if (currentRound.value.status === 'LOCKED') {
    if (isFeedbackOnlyCompetition.value) {
      return {
        tone: canPublishResults.value ? 'ready' : 'done',
        title: '首轮诊断已固定',
        detail: canPublishResults.value ? '可以发布给厂商和公开结果页' : '诊断结果已固定',
        action: canPublishResults.value ? 'goToResults' : '',
      }
    }
    if (currentRoundIsTerminal.value) {
      return {
        tone: 'done',
        title: '决赛轮结果已固定',
        detail: '总冠军结果已固定，请确认奖项并发布结果',
        action: 'goToResults',
      }
    }
    return {
      tone: canCreateNextRound.value ? 'ready' : 'done',
      title: `${currentRound.value.name}结果已固定`,
      detail: isMedalRound(currentRound.value) ? '组别奖项已生成，下一步创建决赛轮' : (canCreateNextRound.value ? `${advancedPool.value.length} 款晋级酒可用于${nextRoundName.value}` : '本轮结果已固定'),
      action: canCreateNextRound.value ? 'createNextRound' : '',
    }
  }
  return {
    tone: 'ready',
    title: '继续推进当前轮次',
    detail: roundNextStepText.value,
    action: '',
  }
}

async function handleRoundPyramidNode(node) {
  if (node.kind === 'round' && node.roundId) {
    await selectRound(node.roundId)
    return
  }
  if (node.kind === 'placeholder' && node.actionable) {
    openCreateRoundDialog()
    return
  }
  if (node.kind === 'result' && node.actionable) {
    await handleDetailTabChange('results')
  }
}

async function selectPyramidTable(node, table) {
  if (node.kind !== 'round' || !node.roundId) return
  if (!(await selectRound(node.roundId))) return
  selectedRoundTableId.value = table.id
}

async function submitRankingRoundById(roundId) {
  if (!(await selectRound(roundId))) return
  submitRankingRound()
}

function lockRoundById(roundId) {
  const round = rounds.value.find((item) => item.id === roundId)
  if (!round || round.status !== 'SUBMITTED') return
  round.status = 'LOCKED'
  round.tables.forEach((table) => { table.status = 'LOCKED' })
  refreshAdvancedPoolFromRound(round)
  ElMessage.success(`${round.name}已锁定`)
}

function countRoundEntries(round) {
  return new Set((round?.tables || []).flatMap((table) => table.entryUuids)).size
}

function countRoundTarget(round) {
  return (round?.tables || []).reduce((sum, table) => sum + Number(table.targetCount || 0), 0)
}

function resolveRoundTargetLabel(round) {
  if (isFeedbackOnlyCompetition.value && round?.type === 'SCORE') return '诊断'
  if (round?.type === 'SCORE') return '晋级'
  const modes = new Set((round?.tables || []).map((table) => table.targetMode).filter(Boolean))
  if (modes.size === 1 && modes.has('MEDALS')) return '奖项名额'
  if (modes.size === 1 && modes.has('CHAMPION')) return '总冠军'
  return '晋级数量'
}

function formatRoundTargetDisplay(round) {
  if (isFeedbackOnlyCompetition.value && round?.type === 'SCORE') return '首轮诊断'
  const total = countRoundTarget(round)
  const targets = [...new Set((round?.tables || []).map((table) => Number(table.targetCount || 0)).filter(Boolean))]
  if ((round?.tables || []).every((table) => table.targetMode === 'MEDALS')) {
    return targets.length === 1 ? `每桌金银铜 ${targets[0]} 个名额，共 ${total}` : `共 ${total} 个名额`
  }
  if ((round?.tables || []).every((table) => table.targetMode === 'CHAMPION')) {
    return `总冠军 ${total} 名`
  }
  return targets.length === 1 ? `每桌晋级 ${targets[0]} 款，共 ${total}` : `共 ${total} 款`
}

function formatRoundNodeTargetDisplay(round) {
  if (isFeedbackOnlyCompetition.value && round?.type === 'SCORE') return '诊断'
  const tableCount = round?.tables?.length || 0
  const targetCount = countRoundTarget(round)
  if ((round?.tables || []).every((table) => table.targetMode === 'MEDALS')) {
    return `金银铜 ${tableCount} 桌`
  }
  if ((round?.tables || []).every((table) => table.targetMode === 'CHAMPION')) {
    return '总冠军 1 名'
  }
  return `晋级 ${targetCount} 款`
}

function getPoolEntriesForRound(round) {
  if (round?.type === 'SCORE') return roundEntryPool.value.filter((entry) => entry.stored)
  if (round?.type === 'RANKING') {
    return (round.sourceEntryUuids || [])
      .map((uuid) => roundEntryPool.value.find((entry) => entry.uuid === uuid))
      .filter(Boolean)
  }
  return advancedPool.value
}

function buildRoundValidationIssues(round) {
  if (!round) return ['请先创建轮次']
  const issues = []
  if (round.type === 'RANKING' && !round.sourceReady) {
    const submittedCount = Number(round.sourceSubmittedTableCount || 0)
    const tableCount = Number(round.sourceTableCount || 0)
    const remainingCount = Math.max(0, tableCount - submittedCount)
    issues.push(remainingCount ? `上一轮还有 ${remainingCount} 桌待确认` : '等待上一轮桌次确认')
  }
  if (round.type === 'RANKING' && round.sourceReady && !round.sourceLocked) issues.push('请先锁定上一轮')
  if (round.type === 'RANKING' && round.sourceReady && !round.candidatesSynced) issues.push('分桌中存在已失效的晋级酒款，请刷新后重试')
  if (!round.tables.length) issues.push(`${round.name}至少需要 1 张桌`)
  const tableNames = round.tables.map((table) => table.name?.trim() || '')
  const duplicateTableNames = tableNames.filter((name, index, list) => name && list.indexOf(name) !== index)
  if (tableNames.some((name) => !name)) issues.push('评审桌名称不能为空')
  if (duplicateTableNames.length) issues.push(`轮次桌名称不能重复：${duplicateTableNames[0]}`)
  const assigned = round.tables.flatMap((table) => table.entryUuids)
  const championRound = round.tables.some((table) => table.targetMode === 'CHAMPION')
  if (!assigned.length) issues.push(`${round.name}尚未分配酒款`)
  // 决赛轮允许少放组别冠军，未分桌的冠军视为不参与总冠军评选；其他排序轮仍要求候选全部分桌。
  if (assigned.length && round.type === 'RANKING' && round.sourceReady && !championRound) {
    const assignedSet = new Set(assigned)
    const unassignedCount = (round.sourceEntryUuids || []).filter((uuid) => !assignedSet.has(uuid)).length
    if (unassignedCount) issues.push(`还有 ${unassignedCount} 款晋级酒款未分桌`)
  }
  const duplicates = assigned.filter((uuid, index, list) => list.indexOf(uuid) !== index)
  if (duplicates.length) issues.push(`${round.name}存在重复分配酒款`)
  round.tables.forEach((table) => issues.push(...getRoundTableIssues(table, round)))
  return [...new Set(issues)]
}

function getRoundPublishStageIssue(round) {
  if (round?.status !== 'DRAFT') return ''
  if (round.type === 'SCORE' && competition.value?.status !== 'JUDGING_PREP') {
    if (competition.value?.status === 'REGISTRATION_OPEN') {
      return '报名仍在进行，当前轮次会保留为预排草稿；截止报名并进入评审准备中后才能发布给评审'
    }
    if (competition.value?.status === 'REGISTRATION_CLOSED') return '进入评审准备中后才能发布首轮'
    return '发布报名并进入评审准备中后才能发布首轮'
  }
  if (round.type === 'RANKING' && !['JUDGING', 'RESULT_CONFIRMING'].includes(competition.value?.status)) {
    return '当前阶段不能发布排序轮'
  }
  return ''
}

function getRoundTableIssues(table, round = currentRound.value) {
  const issues = []
  const targetLabel = resolveTableTargetLabel(table)
  const tableName = table.name?.trim() || '未命名评审桌'
  if (!table.name?.trim()) issues.push('评审桌名称不能为空')
  if (!table.captainPublicId) issues.push(`${tableName}缺少桌长`)
  if (!table.entryUuids.length) issues.push(`${tableName}尚未分配酒款`)
  const disabledJudgeCount = countDisabledJudges(getRoundTableJudgeRefs(table)
    .filter((ref) => ref.active)
    .map((ref) => ref.judgePublicId))
  if (disabledJudgeCount) issues.push(`${tableName}有 ${disabledJudgeCount} 位评审已停用，请替换或移除`)
  if (round?.type === 'SCORE') {
    if (isFeedbackOnlyCompetition.value) return issues
    if (round.status !== 'DRAFT') return issues
    const groups = getScoreTableGroups(table)
    if (groups.length > 1) {
      for (const group of groups) {
        const label = [tableName, group.categoryName].join(' · ')
        if (group.categoryId == null) issues.push(tableName + '有酒款缺少参赛组别')
        else if (group.targetCount == null) issues.push(label + '的晋级数量未填写')
        else if (group.targetCount > group.entryCount) issues.push(label + '的晋级数量超过酒款数')
      }
      if (issues.length === 0 && !groups.some((group) => group.targetCount > 0)) {
        issues.push(tableName + '至少需要 1 个晋级名额')
      }
      return issues
    }
  }
  if (!Number(table.targetCount || 0)) issues.push(`${tableName}${targetLabel}不能为空`)
  if (table.targetMode !== 'MEDALS' && Number(table.targetCount || 0) > table.entryUuids.length) issues.push(`${tableName}${targetLabel}超过候选酒款数`)
  if (table.targetMode === 'MEDALS' && Number(table.targetCount || 0) !== 3) issues.push(`${tableName}奖牌轮固定为金、银、铜 3 个名额`)
  if (table.targetMode === 'CHAMPION' && Number(table.targetCount || 0) !== 1) issues.push(`${tableName}决赛轮固定为总冠军 1 名`)
  return issues
}

function getRoundTableAdvisories(table) {
  return buildJudgeAdvisories({
    label: table?.name?.trim() || '未命名评审桌',
    captainPublicId: table?.captainPublicId,
    judgeRefs: getRoundTableJudgeRefs(table),
    entries: resolveAdvisoryEntries(table?.entryUuids),
  })
}

function getBaseTableAdvisories(judgeTable) {
  const assignments = assignmentsForTable(judgeTable)
  const roundTable = currentRoundTables.value.find((item) => item.tableName === judgeTable.tableName)
  return buildJudgeAdvisories({
    label: judgeTable?.tableName?.trim() || '未命名评审桌',
    captainPublicId: assignments.find((assignment) => assignment.role === 'CAPTAIN')?.judgePublicId,
    judgeRefs: assignments.map((assignment) => ({ judgePublicId: assignment.judgePublicId, active: true })),
    entries: resolveAdvisoryEntries(roundTable?.entryUuids),
  })
}

function getRoundTableJudgeRefs(table) {
  const refs = []
  if (table?.captainPublicId) refs.push({ judgePublicId: table.captainPublicId, active: true })
  ;(table?.members || []).forEach((member) => {
    if (member?.judgePublicId) refs.push({ judgePublicId: member.judgePublicId, active: member.status !== 'REMOVED' })
  })
  if (refs.length) return refs
  // 首轮预排草稿的成员可能尚未同步，退回基础桌配置读取
  const baseTable = judgeTableForm.find((item) => item.tableName === table?.name)
  if (baseTable) {
    assignmentsForTable(baseTable).forEach((assignment) => refs.push({ judgePublicId: assignment.judgePublicId, active: true }))
  }
  return refs
}

function resolveAdvisoryEntries(entryUuids) {
  return (entryUuids || [])
    .map((uuid) => roundEntryPool.value.find((entry) => entry.uuid === uuid))
    .filter((entry) => entry?.breweryCompanyName || entry?.breweryId)
}

function buildJudgeAdvisories({ label, captainPublicId, judgeRefs, entries }) {
  const advisories = []
  const activeIds = [...new Set(judgeRefs.filter((ref) => ref.active).map((ref) => ref.judgePublicId).filter(Boolean))]
  if (activeIds.length && activeIds.every((publicId) => publicId === captainPublicId)) {
    advisories.push(`${label}只有桌长，没有普通评审`)
  }
  const conflictJudges = [...new Set(judgeRefs.map((ref) => ref.judgePublicId).filter(Boolean))]
    .map((publicId) => getJudge(publicId))
    .filter((judge) => (judge?.breweryConflictFlag && judge?.breweryConflictText) || judge?.phoneBreweryConflictFlag)
  conflictJudges.forEach((judge) => {
    const keywords = splitBreweryConflictKeywords(judge.breweryConflictText)
    entries.forEach((entry) => {
      if (isPhoneBreweryConflictMatch(judge, entry)) {
        advisories.push(`本桌存在手机号匹配回避：${judge.name || '未知评审'} / ${entry.breweryCompanyName || judge.phoneConflictBreweryName || '关联厂牌'}`)
        return
      }
      if (isBreweryConflictMatch(keywords, entry.breweryCompanyName)) {
        advisories.push(`本桌可能存在回避风险：${judge.name || '未知评审'} / ${entry.breweryCompanyName}`)
      }
    })
  })
  return [...new Set(advisories)]
}

function splitBreweryConflictKeywords(text) {
  return String(text || '')
    .split(/[\n\r,，、;；]/)
    .map((item) => item.trim().toLowerCase())
    .filter((item) => item.length >= 2)
}

function isBreweryConflictMatch(keywords, breweryName) {
  const brewery = String(breweryName || '').trim().toLowerCase()
  if (!brewery) return false
  return keywords.some((keyword) => keyword.includes(brewery) || brewery.includes(keyword))
}

function isPhoneBreweryConflictMatch(judge, entry) {
  if (!judge?.phoneBreweryConflictFlag || !entry) return false
  if (judge.phoneConflictBreweryId == null || entry.breweryId == null) {
    return isBreweryConflictMatch(splitBreweryConflictKeywords(judge.phoneConflictBreweryName), entry.breweryCompanyName)
  }
  const conflictBreweryId = Number(judge.phoneConflictBreweryId)
  const entryBreweryId = Number(entry.breweryId)
  if (Number.isFinite(conflictBreweryId) && Number.isFinite(entryBreweryId) && conflictBreweryId === entryBreweryId) {
    return true
  }
  return isBreweryConflictMatch(splitBreweryConflictKeywords(judge.phoneConflictBreweryName), entry.breweryCompanyName)
}

function getRoundEntryAssignment(uuid) {
  const table = currentRoundTables.value.find((item) => item.entryUuids.includes(uuid))
  return table?.name || ''
}

function usesRoundJudgePoolForCurrentRound() {
  return currentRound.value?.type === 'RANKING'
    || (currentRound.value?.type === 'SCORE' && !currentRound.value?.isPreparationDraft)
}

const usesRoundJudgePool = computed(() => usesRoundJudgePoolForCurrentRound())

function compareRoundJudgePoolOrder(left, right) {
  const leftAssigned = isRoundJudgeAssigned(left.publicId)
  const rightAssigned = isRoundJudgeAssigned(right.publicId)
  if (leftAssigned !== rightAssigned) return leftAssigned ? 1 : -1
  return judgePool.value.findIndex((judge) => judge.publicId === left.publicId)
    - judgePool.value.findIndex((judge) => judge.publicId === right.publicId)
}

function isRoundJudgeAssigned(judgePublicId) {
  return currentRoundTables.value.some((table) => (
    table.captainPublicId === judgePublicId
      || getTableParticipantPublicIds(table).includes(judgePublicId)
  ))
}

function inferTableScope(table, poolEntries = currentPoolEntries.value) {
  const entries = (table?.entryUuids || [])
    .map((uuid) => poolEntries.find((entry) => entry.uuid === uuid))
    .filter(Boolean)
  const categories = new Map()
  entries.forEach((entry) => {
    if (entry.categoryId == null) return
    categories.set(entry.categoryId, entry.categoryName || getCategoryNameById(entry.categoryId))
  })
  if (!entries.length || categories.size === 0) {
    return { categoryId: null, categoryMode: 'EMPTY', categoryName: '' }
  }
  if (categories.size === 1) {
    const [[categoryId, categoryName]] = [...categories.entries()]
    return { categoryId, categoryMode: 'CATEGORY', categoryName }
  }
  return { categoryId: null, categoryMode: 'MIXED', categoryName: '混合' }
}

function getScoreTableGroups(table, poolEntries = currentPoolEntries.value) {
  const assigned = new Set(table.entryUuids || [])
  const targets = new Map((table.categoryAdvanceTargets || []).map((item) => [String(item.categoryId), item.targetCount]))
  const groups = new Map()
  for (const entry of poolEntries) {
    if (!assigned.has(entry.uuid)) continue
    const categoryId = entry.categoryId ?? null
    const key = String(categoryId)
    if (!groups.has(key)) {
      groups.set(key, {
        categoryId,
        categoryName: categoryId == null ? '未分组' : (entry.categoryName || getCategoryNameById(categoryId)),
        entryCount: 0,
        targetCount: targets.get(key) ?? null,
      })
    }
    groups.get(key).entryCount++
  }
  const order = new Map((competition.value?.categories || []).map((item, index) => [String(item.id), index]))
  return [...groups.values()].sort((left, right) => (
    (order.get(String(left.categoryId)) ?? Infinity) - (order.get(String(right.categoryId)) ?? Infinity)
      || Number(left.categoryId ?? Infinity) - Number(right.categoryId ?? Infinity)
  ))
}

function syncRoundTableScope(table, poolEntries = currentPoolEntries.value, round = currentRound.value) {
  if (!table) return
  const scope = inferTableScope(table, poolEntries)
  table.categoryId = scope.categoryId
  table.categoryMode = scope.categoryMode
  table.categoryName = scope.categoryName
  if (round?.type !== 'SCORE' || round.status !== 'DRAFT' || isFeedbackOnlyCompetition.value) return
  const groups = getScoreTableGroups(table, poolEntries)
  const configuredGroups = groups.filter((group) => group.targetCount != null)
  if (groups.length > 1) {
    if (table.categoryAdvanceTargets?.length) {
      table.targetCount = configuredGroups.reduce((sum, group) => sum + group.targetCount, 0)
    }
    table.categoryAdvanceTargets = configuredGroups.map(({ categoryId, targetCount }) => ({ categoryId, targetCount }))
  } else if (table.categoryAdvanceTargets?.length || !table.targetCount) {
    const [group] = groups
    table.targetCount = group?.targetCount > 0 && group.targetCount <= group.entryCount ? group.targetCount : null
    table.categoryAdvanceTargets = []
  }
}

function getCategoryNameById(categoryId) {
  return competition.value?.categories?.find((item) => item.id === categoryId)?.name
    || currentPoolEntries.value.find((entry) => entry.categoryId === categoryId)?.categoryName
    || '未命名组别'
}

function resetEntryAutoAssignForm(table = null) {
  entryAutoAssignForm.mode = 'quick'
  entryAutoAssignForm.categoryId = table?.categoryId ?? null
  entryAutoAssignForm.quantity = 1
  entryAutoAssignForm.codes = ''
  entryAutoAssignForm.boxNumber = ''
}

function normalizeEntryCode(value) {
  return String(value || '').trim().toLocaleUpperCase('zh-CN')
}

function buildEntryCodeAssignPreview(value) {
  const rawCodes = String(value || '').trim().split(/\s+/u).filter(Boolean)
  const normalizedCodes = rawCodes.map(normalizeEntryCode)
  const counts = new Map()
  normalizedCodes.forEach((code) => counts.set(code, (counts.get(code) || 0) + 1))
  const duplicateCodes = [...counts.entries()].filter(([, count]) => count > 1).map(([code]) => code)
  const entryByCode = new Map()
  currentPoolEntries.value.forEach((entry) => {
    const code = normalizeEntryCode(entry.shortCode)
    if (code) entryByCode.set(code, entry)
  })
  const uniqueCodes = [...new Set(normalizedCodes)]
  const missingCodes = uniqueCodes.filter((code) => !entryByCode.has(code))
  const entries = uniqueCodes.map((code) => entryByCode.get(code)).filter(Boolean)
  const occupied = entries
    .map((entry) => ({ code: entry.shortCode, tableName: getRoundEntryAssignment(entry.uuid) }))
    .filter((item) => item.tableName)
  const issues = []
  if (duplicateCodes.length) issues.push(`重复编号：${duplicateCodes.join('、')}`)
  if (missingCodes.length) issues.push(`当前轮次不可分配：${missingCodes.join('、')}`)
  if (occupied.length) {
    issues.push(`已分配：${occupied.map((item) => `${item.code}（${item.tableName}）`).join('、')}`)
  }
  return { inputCount: rawCodes.length, entries, issues }
}

function toggleEntrySelection(uuid) {
  if (selectedEntryUuids.value.includes(uuid)) {
    selectedEntryUuids.value = selectedEntryUuids.value.filter((item) => item !== uuid)
    return
  }
  selectedEntryUuids.value = [...selectedEntryUuids.value, uuid]
}

function clearEntrySelection() {
  selectedEntryUuids.value = []
}

function openEntryAutoAssignDialog(tableId) {
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table || currentRound.value?.status !== 'DRAFT') return
  entryAutoAssignTableId.value = tableId
  resetEntryAutoAssignForm(table)
  entryAutoAssignDialogOpen.value = true
}

function closeEntryAutoAssignDialog() {
  entryAutoAssignDialogOpen.value = false
  entryAutoAssignTableId.value = ''
  resetEntryAutoAssignForm()
}

function confirmEntryAutoAssign() {
  const table = entryAutoAssignTable.value
  if (!table) return
  if (entryAutoAssignForm.mode === 'box') {
    const preview = entryBoxAssignPreview.value
    if (!preview.entries.length) {
      ElMessage.warning('当前箱号没有可加入的酒款')
      return
    }
    table.entryUuids.push(...preview.entries.map((entry) => entry.uuid))
    syncRoundTableScope(table)
    markRoundAllocationDirty()
    clearEntrySelection()
    closeEntryAutoAssignDialog()
    ElMessage.success(`${table.name} 已按箱号加入 ${preview.entries.length} 款酒`)
    return
  }
  if (entryAutoAssignForm.mode === 'codes') {
    const preview = entryCodeAssignPreview.value
    if (!preview.entries.length) {
      ElMessage.warning('请输入要分配的参赛编号')
      return
    }
    if (preview.issues.length) {
      ElMessage.warning('请先处理编号中的异常项')
      return
    }
    table.entryUuids.push(...preview.entries.map((entry) => entry.uuid))
    syncRoundTableScope(table)
    markRoundAllocationDirty()
    clearEntrySelection()
    closeEntryAutoAssignDialog()
    ElMessage.success(`${table.name} 已按编号分配 ${preview.entries.length} 款酒`)
    return
  }
  const categoryId = entryAutoAssignForm.categoryId
  if (!categoryId) {
    ElMessage.warning('请选择范围')
    return
  }
  const quantity = Math.max(Number(entryAutoAssignForm.quantity || 1), 1)
  const candidates = currentPoolEntries.value
    .filter((entry) => entry.categoryId === categoryId && !getRoundEntryAssignment(entry.uuid))
    .slice(0, quantity)
  if (!candidates.length) {
    ElMessage.warning('当前范围没有可加入酒款')
    return
  }
  candidates.forEach((entry) => {
    table.entryUuids.push(entry.uuid)
  })
  syncRoundTableScope(table)
  markRoundAllocationDirty()
  clearEntrySelection()
  closeEntryAutoAssignDialog()
  ElMessage.success(`${table.name} 已加入 ${candidates.length} 款酒`)
}

function addSelectedEntriesToTable() {
  if (!selectedEntryUuids.value.length) {
    ElMessage.warning('请先选择酒款')
    return
  }
  selectedEntryUuids.value.forEach((uuid) => addEntryToSelectedRoundTable(uuid, false))
  ElMessage.success(`已加入 ${selectedEntryUuids.value.length} 款酒`)
  clearEntrySelection()
}

function addEntryToSelectedRoundTable(uuid, notify = true) {
  const table = selectedRoundTable.value
  if (!table) {
    ElMessage.warning('请先选择要加入的轮次桌')
    return
  }
  if (isLiveRoundEntryChange()) {
    openLiveEntryAdd(table, uuid)
    return
  }
  if (currentRound.value?.status !== 'DRAFT') return
  const entry = currentPoolEntries.value.find((item) => item.uuid === uuid)
  if (!entry) return
  currentRoundTables.value.forEach((item) => {
    if (!item.entryUuids.includes(uuid)) return
    item.entryUuids = item.entryUuids.filter((entryUuid) => entryUuid !== uuid)
    syncRoundTableScope(item)
  })
  table.entryUuids.push(uuid)
  syncRoundTableScope(table)
  markRoundAllocationDirty()
  if (notify) ElMessage.success(`${uuid} 已加入 ${table.name}`)
}

async function updateRoundTableCaptain(tableId, judgePublicId) {
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  if (isLiveRoundMemberChange()) {
    const previousCaptain = table.captainPublicId
    if (!judgePublicId && previousCaptain) {
      openLiveJudgeLeave(table, previousCaptain, 'CAPTAIN')
      return
    }
    if (judgePublicId && judgePublicId !== previousCaptain) {
      const judge = getJudge(judgePublicId)
      openBusinessConfirm({
        action: 'changeRoundJudgeMembers',
        kicker: '更换桌长',
        title: `确认由${judge?.name || '该评委'}接任桌长？`,
        copy: '已完成的评分和汇总会保留，新桌长接手当前桌后续任务。',
        summary: [
          { label: '评审桌', value: table.name || '-' },
          { label: '原桌长', value: getJudge(previousCaptain)?.name || '未指定' },
          { label: '新桌长', value: judge?.name || judgePublicId },
        ],
        reasonLabel: '调整原因',
        reasonPlaceholder: '例如：原桌长临时离场',
        confirmText: '确认更换',
        loadingText: '调整中',
        payload: {
          tableId,
          add: [{ judgePublicId, role: 'CAPTAIN' }],
          removeJudgePublicIds: previousCaptain ? [previousCaptain] : [],
          captainJudgePublicId: judgePublicId,
        },
      })
    }
    return
  }
  if (currentRound.value?.status !== 'DRAFT') return
  if (judgePublicId && table.captainPublicId && table.captainPublicId !== judgePublicId) {
    ElMessage.warning('该桌已有桌长，请先移除当前桌长再加入')
    return
  }
  if (judgePublicId) {
    const busyTable = findRoundTableHoldingJudge(judgePublicId, table.id)
    if (busyTable) {
      if (!(await confirmJudgeMove(judgePublicId, busyTable, table))) return
      detachRoundJudgeFromOtherTables(judgePublicId, table.id)
    }
  }
  table.captainPublicId = judgePublicId
  table.members = [
    ...(judgePublicId ? [{
      judgePublicId,
      name: getJudge(judgePublicId)?.name || '',
      role: 'CAPTAIN',
      roleLabel: '桌长',
      systemTaskRequired: true,
    }] : []),
    ...(table.members || []).filter((member) => member.role !== 'CAPTAIN' && member.judgePublicId !== judgePublicId),
  ]
  table.participantPublicIds = getTableParticipantPublicIds(table)
  markRoundAllocationDirty()
}

function updateRoundTableName(tableId, value, options = {}) {
  if (!currentRound.value || currentRound.value.status !== 'DRAFT') return
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  const nextName = String(value ?? '')
  if (table.name === nextName && !options.commit) return
  table.name = options.commit ? nextName.trim() : nextName
  if (currentRound.value.isPreparationDraft) {
    const baseTable = findBaseJudgeTableForDraftRoundTable(tableId)
    if (baseTable) baseTable.tableName = table.name
  }
  if (options.commit) {
    markRoundAllocationDirty()
    scheduleRoundTableNameAutoSave()
  } else {
    markRoundAllocationDirty({ schedule: false })
    clearRoundTableNameAutoSave()
  }
}

function findBaseJudgeTableForDraftRoundTable(tableId) {
  const prefix = 'draft-table-'
  if (typeof tableId !== 'string' || !tableId.startsWith(prefix)) return null
  const localId = tableId.slice(prefix.length)
  return judgeTableForm.find((table) => table.localId === localId) || null
}

function clearRoundTableNameAutoSave() {
  if (!roundTableNameAutoSaveTimer) return
  window.clearTimeout(roundTableNameAutoSaveTimer)
  roundTableNameAutoSaveTimer = null
}

function scheduleRoundTableNameAutoSave() {
  clearRoundTableNameAutoSave()
  roundTableNameAutoSaveTimer = window.setTimeout(async () => {
    roundTableNameAutoSaveTimer = null
    if (!currentRound.value || currentRound.value.status !== 'DRAFT') return
    if (hasRoundTableNameIssues(currentRound.value)) return
    await autoSaveAllocationDraft(allocationMode.value)
  }, 900)
}

function hasRoundTableNameIssues(round) {
  const names = (round?.tables || []).map((table) => table.name?.trim() || '')
  return names.some((name) => !name) || new Set(names).size !== names.length
}

function setRoundCaptainForSelectedTable(judgePublicId) {
  const table = selectedRoundTable.value
  if (!table || (!isLiveRoundMemberChange() && currentRound.value?.status !== 'DRAFT')) return
  updateRoundTableCaptain(table.id, judgePublicId)
}

function getTableParticipantPublicIds(table) {
  return (table?.members || [])
    .filter((member) => member.role !== 'CAPTAIN' && member.status !== 'REMOVED')
    .map((member) => member.judgePublicId)
    .filter((publicId) => publicId && publicId !== table?.captainPublicId)
}

function findRoundTableHoldingJudge(judgePublicId, excludeTableId) {
  return currentRoundTables.value.find((item) => item.id !== excludeTableId
    && (item.captainPublicId === judgePublicId || getTableParticipantPublicIds(item).includes(judgePublicId)))
}

function detachRoundJudgeFromOtherTables(judgePublicId, keepTableId) {
  currentRoundTables.value.forEach((table) => {
    if (table.id === keepTableId) return
    let changed = false
    if (table.captainPublicId === judgePublicId) {
      table.captainPublicId = ''
      changed = true
    }
    const members = table.members || []
    const nextMembers = members.filter((member) => (
      member.status === 'REMOVED' || member.judgePublicId !== judgePublicId
    ))
    if (nextMembers.length !== members.length) {
      table.members = nextMembers
      changed = true
    }
    if (changed) table.participantPublicIds = getTableParticipantPublicIds(table)
  })
}

async function confirmJudgeMove(judgePublicId, fromTable, toTable) {
  const judge = getJudge(judgePublicId)
  try {
    await ElMessageBox.confirm(
      `${judge?.name || '该评审'}目前在${fromTable.name || '其他桌'}，移动到${toTable.name || '当前桌'}后原桌会空出该位置。`,
      '调整评审位置',
      { confirmButtonText: '确认移动', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return false
  }
  return true
}

async function addRoundParticipantToSelectedTable(judgePublicId, role = 'PROFESSIONAL') {
  const table = selectedRoundTable.value
  if (!table) return
  if (isLiveRoundMemberChange()) {
    const judge = getJudge(judgePublicId)
    const memberRole = currentRound.value?.type === 'SCORE' ? normalizeScoreJudgeRole(role) : 'PROFESSIONAL'
    const memberRoleLabel = currentRound.value?.type === 'SCORE' ? roleLabels[memberRole] : '参与评审'
    const removedBefore = currentRoundTables.value.some((item) => (item.members || [])
      .some((member) => member.judgePublicId === judgePublicId && member.status === 'REMOVED'))
    openBusinessConfirm({
      action: 'changeRoundJudgeMembers',
      kicker: removedBefore ? '评委回场' : '现场加人',
      title: `确认${removedBefore ? '重新加入' : '加入'}${judge?.name || '该评委'}？`,
      copy: '加入后将承担当前桌尚未完成的评分和后续确认任务。',
      summary: [
        { label: '评审桌', value: table.name || '-' },
        { label: '角色', value: memberRoleLabel },
      ],
      confirmText: removedBefore ? '确认回场' : '确认加入',
      loadingText: '加入中',
      payload: {
        tableId: table.id,
        add: [{ judgePublicId, role: memberRole }],
        removeJudgePublicIds: [],
      },
    })
    return
  }
  if (currentRound.value?.status !== 'DRAFT') return
  if (!judgePublicId || judgePublicId === table.captainPublicId) {
    ElMessage.warning('桌长不需要重复加入参与评审')
    return
  }
  const busyTable = findRoundTableHoldingJudge(judgePublicId, table.id)
  if (busyTable) {
    if (!(await confirmJudgeMove(judgePublicId, busyTable, table))) return
    detachRoundJudgeFromOtherTables(judgePublicId, table.id)
  }
  if (getTableParticipantPublicIds(table).includes(judgePublicId)) return
  const judge = getJudge(judgePublicId)
  table.members = [
    ...(table.members || []),
    {
      judgePublicId,
      name: judge?.name || '',
      role: currentRound.value?.type === 'SCORE' ? normalizeScoreJudgeRole(role) : 'PROFESSIONAL',
      roleLabel: currentRound.value?.type === 'SCORE' ? roleLabels[normalizeScoreJudgeRole(role)] : '参与评审',
      systemTaskRequired: currentRound.value?.type === 'SCORE',
    },
  ]
  table.participantPublicIds = getTableParticipantPublicIds(table)
  markRoundAllocationDirty()
}

function dropRoundJudge(tableId, role) {
  if (!draggingItem.value || draggingItem.value.type !== 'judge') return
  if (!isLiveRoundMemberChange() && currentRound.value?.status !== 'DRAFT') return
  selectedRoundTableId.value = tableId
  if (role === 'CAPTAIN') {
    updateRoundTableCaptain(tableId, draggingItem.value.judgePublicId)
  } else {
    addRoundParticipantToSelectedTable(draggingItem.value.judgePublicId, role)
  }
  clearDrag()
}

// 拖到某张评委卡上：替换该位评委（拖到泳道空白处仍是新增）。
async function dropOnRoundMember(tableId, targetJudgePublicId, laneRole) {
  const dragged = draggingItem.value
  clearDrag()
  if (!dragged || dragged.type !== 'judge') return
  const newPublicId = dragged.judgePublicId
  if (!newPublicId || newPublicId === targetJudgePublicId) return
  if (!isLiveRoundMemberChange() && currentRound.value?.status !== 'DRAFT') return
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  const newJudge = getJudge(newPublicId)
  const oldJudge = getJudge(targetJudgePublicId)
  const replacingCaptain = laneRole === 'CAPTAIN' || table.captainPublicId === targetJudgePublicId

  // 进行中轮且换的是桌长：沿用既有"更换桌长"流程（自带确认）。
  if (replacingCaptain && isLiveRoundMemberChange()) {
    updateRoundTableCaptain(tableId, newPublicId)
    return
  }

  const memberRole = replacingCaptain
    ? 'CAPTAIN'
    : (currentRound.value?.type === 'SCORE' ? normalizeScoreJudgeRole(laneRole) : 'PROFESSIONAL')
  const memberRoleLabel = replacingCaptain ? '桌长' : (currentRound.value?.type === 'SCORE' ? roleLabels[memberRole] : '参与评审')
  const replaceSummary = `${oldJudge?.name || memberRoleLabel} → ${newJudge?.name || '该评委'}`

  if (isLiveRoundMemberChange()) {
    openBusinessConfirm({
      action: 'changeRoundJudgeMembers',
      kicker: '替换评委',
      title: `确认用${newJudge?.name || '该评委'}替换${oldJudge?.name || '该评审'}？`,
      copy: '被替换评委会标记离场，新评委接手其未完成的评分与确认任务；历史评分与确认记录保留。',
      summary: [
        { label: '评审桌', value: table.name || '-' },
        { label: '角色', value: memberRoleLabel },
        { label: '替换', value: replaceSummary },
      ],
      reasonLabel: '替换原因',
      reasonPlaceholder: '例如：评委临时更换',
      confirmText: '确认替换',
      loadingText: '处理中',
      payload: {
        tableId,
        add: [{ judgePublicId: newPublicId, role: memberRole }],
        removeJudgePublicIds: [targetJudgePublicId],
      },
    })
    return
  }

  // 草稿轮：先确认再本地替换，避免误拖到相邻卡片时静默换人。
  try {
    await ElMessageBox.confirm(
      `用${newJudge?.name || '该评委'}替换「${oldJudge?.name || memberRoleLabel}」？原位置会空出。`,
      replacingCaptain ? '更换桌长' : '替换评委',
      { confirmButtonText: '确认替换', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  if (replacingCaptain) {
    table.captainPublicId = newPublicId
    table.members = [
      { judgePublicId: newPublicId, name: newJudge?.name || '', role: 'CAPTAIN', roleLabel: '桌长', systemTaskRequired: true },
      ...(table.members || []).filter((member) => member.role !== 'CAPTAIN'
        && member.judgePublicId !== targetJudgePublicId
        && member.judgePublicId !== newPublicId),
    ]
  } else {
    table.members = (table.members || [])
      .filter((member) => member.judgePublicId !== newPublicId)
      .map((member) => member.judgePublicId === targetJudgePublicId
        ? { ...member, judgePublicId: newPublicId, name: newJudge?.name || '', role: memberRole, roleLabel: memberRoleLabel }
        : member)
  }
  table.participantPublicIds = getTableParticipantPublicIds(table)
  markRoundAllocationDirty()
  ElMessage.success(`${newJudge?.name || '该评委'}已替换${oldJudge?.name || memberRoleLabel}`)
}

function removeRoundParticipant(tableId, judgePublicId) {
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  if (isLiveRoundMemberChange()) {
    const member = (table.members || []).find((item) => item.judgePublicId === judgePublicId && item.status !== 'REMOVED')
    openLiveJudgeLeave(table, judgePublicId, member?.role || 'PROFESSIONAL')
    return
  }
  if (currentRound.value?.status !== 'DRAFT') return
  table.members = (table.members || []).filter((member) => member.role === 'CAPTAIN' || member.judgePublicId !== judgePublicId)
  table.participantPublicIds = getTableParticipantPublicIds(table)
  markRoundAllocationDirty()
}

function isLiveRoundMemberChange() {
  if (currentRound.value?.type === 'SCORE') return currentRound.value?.status === 'PUBLISHED'
  return currentRound.value?.type === 'RANKING' && currentRound.value?.status === 'IN_PROGRESS'
}

function openLiveJudgeLeave(table, judgePublicId, role) {
  const judge = getJudge(judgePublicId)
  const progress = (table.judgeDetails || []).find((item) => item.judgePublicId === judgePublicId)
  openBusinessConfirm({
    action: 'changeRoundJudgeMembers',
    kicker: '评委离场',
    title: `确认${judge?.name || '该评委'}离场？`,
    copy: '已有评分和确认记录会保留，未完成任务及后续确认义务会解除，之后仍可重新加入。',
    summary: [
      { label: '评审桌', value: table.name || '-' },
      { label: '角色', value: roleLabels[role] || (role === 'CAPTAIN' ? '桌长' : '参与评审') },
      { label: '已评分', value: progress ? `${progress.submittedCount || 0} / ${progress.totalCount || 0}` : '0' },
    ],
    reasonLabel: '离场原因',
    reasonPlaceholder: '例如：评委临时有事离场',
    confirmText: '确认离场',
    loadingText: '处理中',
    payload: {
      tableId: table.id,
      add: [],
      removeJudgePublicIds: [judgePublicId],
    },
  })
}

async function runChangeRoundJudgeMembers() {
  const payload = businessConfirm.payload || {}
  const targetRoundId = currentRound.value?.id
  const targetTableId = payload.tableId
  const detail = await changeRoundTableJudgeMembers(competition.value.id, targetRoundId, targetTableId, {
    add: payload.add || [],
    removeJudgePublicIds: payload.removeJudgePublicIds || [],
    captainJudgePublicId: payload.captainJudgePublicId,
    reason: businessConfirm.reason.trim() || '比赛现场评委调整',
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState(targetRoundId, { preferredTableId: targetTableId })
  ElMessage.success(payload.removeJudgePublicIds?.length ? '评委状态已更新，历史评分已保留' : '评委已加入当前桌')
}

function normalizeScoreJudgeRole(role) {
  return role === 'CROSS' ? 'CROSS' : 'PROFESSIONAL'
}

function isLiveRoundEntryChange() {
  return currentRound.value?.type === 'SCORE'
    && (currentRound.value?.status === 'PUBLISHED' || currentRound.value?.status === 'SUBMITTED')
}

function findRoundPoolEntry(uuid) {
  return roundEntryPool.value.find((entry) => entry.uuid === uuid)
    || (competition.value?.entryPool || []).find((entry) => entry.uuid === uuid)
    || null
}

function describePoolEntry(uuid) {
  const entry = findRoundPoolEntry(uuid)
  if (!entry) return uuid
  const code = entry.shortCode && entry.shortCode !== '-' ? entry.shortCode : ''
  return `${entry.name || uuid}${code ? `（${code}）` : ''}`
}

function openLiveEntryRemove(table, uuid) {
  openBusinessConfirm({
    action: 'removeRoundTableEntry',
    kicker: '摘除酒款',
    title: `确认从「${table.name || '评审桌'}」摘除${describePoolEntry(uuid)}？`,
    copy: '该酒款已产生的评分与桌长汇总会保留；如本桌已提交结果会退回进行中，重新加入后可还原。',
    summary: [
      { label: '评审桌', value: table.name || '-' },
      { label: '酒款', value: describePoolEntry(uuid) },
    ],
    reasonLabel: '摘除原因',
    reasonPlaceholder: '例如：样品重复录入、分错评审桌',
    confirmText: '确认摘除',
    loadingText: '处理中',
    payload: { tableId: table.id, entryUuid: uuid },
  })
}

function openLiveEntryAdd(table, uuid) {
  openBusinessConfirm({
    action: 'addRoundTableEntry',
    kicker: '加入酒款',
    title: `确认把${describePoolEntry(uuid)}加入「${table.name || '评审桌'}」？`,
    copy: '回补此前摘除的酒款会还原原评分；新入库的酒款需要本桌重新评分。',
    summary: [
      { label: '评审桌', value: table.name || '-' },
      { label: '酒款', value: describePoolEntry(uuid) },
    ],
    reasonLabel: '加入原因',
    reasonPlaceholder: '例如：现场补录新到样品',
    confirmText: '确认加入',
    loadingText: '处理中',
    payload: { tableId: table.id, entryUuid: uuid },
  })
}

async function runRemoveRoundTableEntry() {
  const payload = businessConfirm.payload || {}
  const targetRoundId = currentRound.value?.id
  const pool = roundEntryPool.value
  const detail = await removeRoundTableEntry(competition.value.id, targetRoundId, payload.tableId, {
    entryUuid: payload.entryUuid,
    reason: businessConfirm.reason.trim(),
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState(targetRoundId, { preferredTableId: payload.tableId })
  roundEntryPool.value = pool
  ElMessage.success('酒款已摘除，历史评分已保留')
}

async function runAddRoundTableEntry() {
  const payload = businessConfirm.payload || {}
  const targetRoundId = currentRound.value?.id
  const pool = roundEntryPool.value
  const detail = await addRoundTableEntry(competition.value.id, targetRoundId, payload.tableId, {
    entryUuid: payload.entryUuid,
    reason: businessConfirm.reason.trim(),
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState(targetRoundId, { preferredTableId: payload.tableId })
  roundEntryPool.value = pool
  ElMessage.success('酒款已加入当前桌')
}

function updateRoundTableScope(tableId, scopeValue) {
  if (currentRound.value?.status !== 'DRAFT') return
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  if (scopeValue === 'MIXED') {
    table.categoryId = null
    table.categoryMode = 'MIXED'
    table.categoryName = '混合'
    markRoundAllocationDirty()
    return
  }
  if (scopeValue?.startsWith('CATEGORY:')) {
    const categoryId = Number(scopeValue.slice('CATEGORY:'.length))
    if (!Number.isFinite(categoryId)) return
    table.categoryId = categoryId
    table.categoryMode = 'CATEGORY'
    table.categoryName = getCategoryNameById(categoryId)
    markRoundAllocationDirty()
    return
  }
  table.categoryId = null
  table.categoryMode = 'EMPTY'
  table.categoryName = ''
  markRoundAllocationDirty()
}

function updateRoundTableTarget(tableId, targetCount) {
  if (currentRound.value?.status !== 'DRAFT') return
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  table.targetCount = Math.max(1, Number(targetCount || 1))
  table.rankings = buildEmptyRankings(table.targetCount, table.targetMode)
  markRoundAllocationDirty()
}

function updateRoundTableCategoryTarget(tableId, categoryId, rawValue) {
  if (currentRound.value?.type !== 'SCORE' || currentRound.value.status !== 'DRAFT') return
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table || categoryId == null) return
  const targetCount = rawValue === '' ? null : Number(rawValue)
  if (targetCount != null && (!Number.isInteger(targetCount) || targetCount < 0 || targetCount > 2147483647)) {
    ElMessage.warning('晋级数量须为非负整数')
    return
  }
  table.categoryAdvanceTargets = (table.categoryAdvanceTargets || [])
    .filter((item) => String(item.categoryId) !== String(categoryId))
  if (targetCount != null) table.categoryAdvanceTargets.push({ categoryId, targetCount })
  table.targetCount = table.categoryAdvanceTargets.reduce((sum, item) => sum + item.targetCount, 0)
  markRoundAllocationDirty()
}

function updateRoundTargetMode(mode) {
  if (!currentRound.value || currentRound.value.type !== 'RANKING' || currentRound.value.status !== 'DRAFT') return
  const normalizedMode = ['TOP_N', 'MEDALS', 'CHAMPION'].includes(mode) ? mode : 'TOP_N'
  const fixedTargetCount = normalizedMode === 'CHAMPION' ? 1 : normalizedMode === 'MEDALS' ? 3 : null
  currentRound.value.tables.forEach((table) => {
    const nextTargetCount = fixedTargetCount || Math.max(1, Number(table.targetCount || createRoundForm.targetCount || 3))
    table.targetMode = normalizedMode
    table.targetCount = nextTargetCount
    table.rankings = buildEmptyRankings(nextTargetCount, normalizedMode)
  })
  markRoundAllocationDirty()
  ElMessage.success(`已切换为${formatTargetModeName(normalizedMode)}`)
}

function addRoundTable() {
  if (!currentRound.value || currentRound.value.status !== 'DRAFT') return
  const tables = currentRound.value.tables
  const mode = currentRound.value.type === 'SCORE' ? 'ADVANCE_COUNT' : (tables[0]?.targetMode || 'TOP_N')
  const targetCount = mode === 'CHAMPION' ? 1 : mode === 'MEDALS' ? 3 : Math.max(1, Number(tables[0]?.targetCount || 3))
  const index = tables.length
  const table = {
    id: `draft-${Date.now()}-${index}`,
    name: resolveDraftRoundTableName(currentRound.value.roundNo, index, index + 1),
    captainPublicId: '',
    categoryId: null,
    categoryMode: 'EMPTY',
    categoryName: '',
    entryUuids: [],
    members: [],
    participantPublicIds: [],
    targetCount,
    targetMode: mode,
    status: 'DRAFT',
    rankings: buildEmptyRankings(targetCount, mode),
  }
  tables.push(table)
  selectedRoundTableId.value = table.id
  markRoundAllocationDirty()
}

function removeEntryFromRoundTable(tableId, uuid) {
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  if (isLiveRoundEntryChange()) {
    openLiveEntryRemove(table, uuid)
    return
  }
  if (currentRound.value?.status !== 'DRAFT') return
  table.entryUuids = table.entryUuids.filter((entryUuid) => entryUuid !== uuid)
  syncRoundTableScope(table)
  if (table.rankings?.length) {
    table.rankings.forEach((slot) => {
      if (slot.uuid === uuid) slot.uuid = ''
    })
  }
  markRoundAllocationDirty()
}

function startEntryDrag(uuid) {
  draggingItem.value = { type: 'entry', uuid }
}

function dropEntryOnRoundTable(tableId) {
  if (!draggingItem.value || draggingItem.value.type !== 'entry') return
  if (currentRound.value?.status !== 'DRAFT') return
  selectedRoundTableId.value = tableId
  addEntryToSelectedRoundTable(draggingItem.value.uuid)
  clearDrag()
}

async function removeRoundTable(tableId) {
  if (!currentRound.value || currentRound.value.status !== 'DRAFT') return
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table) return
  const members = [
    ...(table.captainPublicId ? [{ judgePublicId: table.captainPublicId }] : []),
    ...(table.members || []).filter((member) => member.role !== 'CAPTAIN' && member.status !== 'REMOVED'),
  ]
  const tableLabel = table.name || '未命名评审桌'
  const names = members.map((member) => getJudge(member.judgePublicId)?.name || '未知评审')
  try {
    await ElMessageBox.confirm(
      members.length
        ? `「${tableLabel}」上有 ${names.length} 位评审：${names.join('、')}，删除后回到未分配。`
        : `确认删除「${tableLabel}」？`,
      '删除评审桌',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  currentRound.value.tables = currentRound.value.tables.filter((item) => item.id !== tableId)
  selectedRoundTableId.value = currentRound.value.tables[0]?.id || ''
  markRoundAllocationDirty()
}

function resolveDraftRoundTableName(roundNo, index, tableCount) {
  if (tableCount === 1) return roundNo >= 3 ? '决赛桌' : `${roundNo}A桌`
  return `${roundNo}${String.fromCharCode(65 + index)}桌`
}

async function persistCurrentRoundAllocation(options = {}) {
  const competitionId = options.competitionId || competition.value?.id
  const targetRoundId = options.roundId || currentRound.value?.id
  const targetRound = findAllocationRound(targetRoundId)
  if (!competitionId || !targetRound || targetRound.isPreparationDraft || targetRound.status !== 'DRAFT') return true
  const preferredTableId = selectedRoundTableId.value
  const preferredTableIndex = targetRound.tables.findIndex((table) => String(table.id) === String(preferredTableId))
  const preferredTableName = preferredTableIndex >= 0 ? targetRound.tables[preferredTableIndex]?.name : ''
  const dirtyKey = allocationRoundKey(competitionId, targetRoundId)
  const dirtyVersion = allocationDraftDirtyVersions.get(dirtyKey)
  const payload = buildRoundAllocationPayload(targetRound)
  try {
    const detail = await saveRoundAllocation(competitionId, targetRoundId, payload)
    if (String(competition.value?.id || '') !== String(competitionId)) return true
    const savedRound = (detail.rounds || []).find((round) => String(round.id) === String(targetRoundId))
    if (!clearRoundAllocationDirty(competitionId, targetRoundId, dirtyVersion)) {
      if (savedRound) targetRound.allocationRevision = savedRound.allocationRevision
      scheduleRoundTableNameAutoSave()
      return true
    }
    competition.value = normalizeDetail(detail)
    resetForms()
    const restoredRound = (competition.value.rounds || []).find((round) => String(round.id) === String(targetRoundId))
    const restoredTable = (restoredRound?.tables || []).find((table) => table.name === preferredTableName)
      || (preferredTableIndex >= 0 ? restoredRound?.tables?.[preferredTableIndex] : null)
    applyRoundState(targetRoundId, { preferredTableId: restoredTable?.id || preferredTableId })
    return true
  } catch (error) {
    const message = String(error?.userMessage || error?.message || '')
    if (message.includes('轮次草稿已被更新')) {
      clearRoundAllocationDirty(competitionId, targetRoundId)
      await refreshRoundProgress(true)
      if (!error?.userNotified) ElMessage.warning(message)
      error.userNotified = true
    }
    throw error
  }
}

function buildRoundAllocationPayload(round) {
  const pool = getPoolEntriesForRound(round)
  round.tables.forEach((table) => syncRoundTableScope(table, pool, round))
  return {
    allocationRevision: Number(round.allocationRevision || 0),
    tables: round.tables.map((table, index) => ({
      id: Number.isFinite(Number(table.id)) ? Number(table.id) : undefined,
      name: table.name?.trim() || '',
      captainPublicId: table.captainPublicId,
      categoryId: table.categoryId ?? undefined,
      categoryMode: table.categoryMode || (table.categoryId != null ? 'CATEGORY' : 'EMPTY'),
      targetCount: Number(table.targetCount ?? 0),
      categoryAdvanceTargets: round.type === 'SCORE' && !isFeedbackOnlyCompetition.value
        && getScoreTableGroups(table, pool).length > 1 && (table.categoryAdvanceTargets?.length || !table.targetCount)
        ? (table.categoryAdvanceTargets || [])
        : undefined,
      targetMode: table.targetMode || (round.type === 'SCORE' ? 'ADVANCE_COUNT' : 'TOP_N'),
      sortOrder: index,
      participantPublicIds: getTableParticipantPublicIds(table),
      members: round.type === 'SCORE' ? getTableRoundMemberPayload(table) : [],
      entryUuids: [...(table.entryUuids || [])],
    })),
  }
}

function getTableRoundMemberPayload(table) {
  return (table?.members || [])
    .filter((member) => member.role !== 'CAPTAIN')
    .map((member) => ({
      judgePublicId: member.judgePublicId,
      role: normalizeScoreJudgeRole(member.role),
    }))
    .filter((member) => member.judgePublicId && member.judgePublicId !== table?.captainPublicId)
}

function publishCurrentRound() {
  if (!currentRound.value) return
  const blockedReason = resolveRoundPublishBlockedReason()
  if (blockedReason) {
    openRoundPublishBlockedDialog(blockedReason)
    return
  }
  roundPublishConfirmOpen.value = true
}

function resolveRoundPublishBlockedReason() {
  if (!currentRound.value) return ''
  if (currentRound.value.isPreparationDraft) {
    return roundPublishDisabledReason.value
      || validationIssues.value[0]
      || roundValidationIssues.value[0]
      || ''
  }
  return roundPublishDisabledReason.value
    || roundValidationIssues.value[0]
    || ''
}

async function confirmPublishCurrentRound() {
  if (!currentRound.value || roundPublishLoading.value) return
  roundPublishLoading.value = true
  try {
    clearRoundTableNameAutoSave()
    if (currentRound.value.isPreparationDraft) {
      const createdRound = await enqueueAllocationSave(() => ensureFirstRoundDraft({ silent: true, preferredMode: allocationMode.value }))
      if (!createdRound) return
    }
    const targetRoundId = currentRound.value.id
    if (currentRound.value.status === 'DRAFT') {
      const saved = await autoSaveAllocationDraft(allocationMode.value)
      if (!saved) return
    }
    const detail = await publishRound(competition.value.id, targetRoundId)
    competition.value = normalizeDetail(detail)
    resetForms()
    applyRoundState(targetRoundId)
    roundPublishConfirmOpen.value = false
    ElMessage.success(currentRound.value.type === 'SCORE' ? '当前轮次已发布到评审端' : '排序任务已发布给桌长和参与评审')
  } finally {
    roundPublishLoading.value = false
  }
}

function closeRoundPublishConfirm() {
  if (roundPublishLoading.value) return
  roundPublishConfirmOpen.value = false
}

function openRoundPublishBlockedDialog(message) {
  roundPublishBlockedMessage.value = message || '请先处理发布前检查'
  roundPublishBlockedDialogOpen.value = true
}

function closeRoundPublishBlockedDialog() {
  roundPublishBlockedDialogOpen.value = false
  roundPublishBlockedMessage.value = ''
}

function goToRoundAllocation() {
  if (currentRound.value?.id) applyRoundState(currentRound.value.id, { preferredTableId: selectedRoundTableId.value })
  activeTab.value = 'judges'
  allocationMode.value = 'judges'
}

async function completeFirstRoundAction() {
  if (!currentRound.value) return
  const completionStatus = firstRoundCompletionStatus.value
  if (!completionStatus.ready) {
    ElMessage.warning(completionStatus.hint)
    return
  }
  firstRoundCompleteConfirmOpen.value = true
}

function closeFirstRoundCompleteConfirm() {
  if (firstRoundCompleteLoading.value) return
  firstRoundCompleteConfirmOpen.value = false
}

async function confirmCompleteFirstRound() {
  if (!currentRound.value) return
  const targetRoundId = currentRound.value.id
  firstRoundCompleteLoading.value = true
  try {
    const detail = await completeFirstRound(competition.value.id, targetRoundId)
    competition.value = normalizeDetail(detail)
    resetForms()
    applyRoundState(targetRoundId)
    firstRoundCompleteConfirmOpen.value = false
    ElMessage.success(isFeedbackOnlyCompetition.value ? '首轮已完成，评审结果已锁定' : '首轮已完成，晋级名单已生成')
  } finally {
    firstRoundCompleteLoading.value = false
  }
}

async function overrideRoundScoreConfirmation() {
  if (!competition.value?.id || !roundScoreDetailTable.value?.id) return
  openBusinessConfirm({
    action: 'overrideRoundConfirmation',
    kicker: '现场确认',
    title: '确认跳过同桌确认？',
    copy: '该操作会记录为现场确认，并提交本桌结果。适用于评审离场、设备异常等无法完成常规确认的情况，请填写原因，便于赛后追溯',
    summary: [
      { label: '评审桌', value: roundScoreDetailTable.value.name || '-' },
      { label: '当前轮次', value: currentRound.value?.name || '-' },
      { label: '确认进度', value: roundScoreDetailConfirmationText.value },
    ],
    reasonLabel: '现场确认原因',
    reasonPlaceholder: '例如：参与评审设备异常，现场已纸面确认',
    confirmText: '确认并提交本桌',
    loadingText: '记录中',
  })
}

async function runOverrideRoundScoreConfirmation() {
  const detail = await overrideRoundTableConfirmation(competition.value.id, roundScoreDetailTable.value.id, {
    reason: businessConfirm.reason.trim(),
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState(currentRound.value?.id, { preferredTableId: roundScoreDetailTable.value.id })
  ElMessage.success('已记录现场确认，本桌结果已提交')
}

async function lockCurrentRound() {
  if (!currentRound.value || currentRound.value.status !== 'SUBMITTED') return
  roundLockTargetRoundId.value = currentRound.value.id
  roundLockConfirmOpen.value = true
}

async function lockCurrentDraftSourceRound() {
  if (!canLockCurrentDraftSourceRound.value) return
  roundLockTargetRoundId.value = currentDraftSourceRound.value.id
  roundLockConfirmOpen.value = true
}

function closeRoundLockConfirm() {
  if (roundLockLoading.value) return
  roundLockConfirmOpen.value = false
  roundLockTargetRoundId.value = ''
}

async function confirmLockCurrentRound() {
  const targetRound = roundLockTargetRound.value
  if (!targetRound) return
  const targetRoundId = targetRound.id
  const activeBeforeLock = currentRound.value?.id
  const terminal = isTerminalRound(targetRound)
  roundLockLoading.value = true
  try {
    const detail = await lockRound(competition.value.id, targetRoundId)
    competition.value = normalizeDetail(detail)
    resetForms()
    applyRoundState(targetRoundId === activeBeforeLock ? targetRoundId : activeBeforeLock)
    roundLockConfirmOpen.value = false
    roundLockTargetRoundId.value = ''
    if (terminal) {
      activeTab.value = 'results'
      ElMessage.success('决赛轮已锁定，请确认奖项')
      return
    }
    ElMessage.success(`${targetRound.name || '当前轮次'}已锁定`)
  } finally {
    roundLockLoading.value = false
  }
}

async function deleteCurrentDraftRound() {
  if (!currentRound.value || currentRound.value.type !== 'RANKING' || currentRound.value.status !== 'DRAFT') return
  openBusinessConfirm({
    action: 'deleteDraftRound',
    kicker: '草稿轮删除',
    title: `确认删除${currentRound.value.name || '草稿轮'}？`,
    copy: '删除后，该轮的桌次、人员和酒款分配都会移除，需要重新创建本轮编排',
    summary: [
      { label: '当前轮次', value: currentRound.value.name || '-' },
      { label: '桌数/酒款', value: `${currentRoundTables.value.length} 桌 / ${currentRoundEntryCount.value} 款` },
      { label: '轮次状态', value: currentRoundStatusText.value },
    ],
    confirmText: '删除草稿轮',
    loadingText: '删除中',
  })
}

async function runDeleteCurrentDraftRound() {
  const targetRoundId = currentRound.value.id
  const detail = await deleteDraftRound(competition.value.id, targetRoundId)
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState(rounds.value[rounds.value.length - 1]?.id)
  activeTab.value = rounds.value.length ? 'rounds' : 'results'
  ElMessage.success('草稿轮已删除')
}

function openCreateRoundDialog() {
  if (!canCreateNextRound.value) {
    ElMessage.warning('当前已有待处理的轮次')
    return
  }
  resetCreateRoundForm()
  createRoundDialogOpen.value = true
}

function closeCreateRoundDialog() {
  createRoundDialogOpen.value = false
}

async function finishCreateRound() {
  const lastRound = rounds.value[rounds.value.length - 1]
  if (!lastRound) return
  const mode = createRoundForm.targetMode
  const targetCount = mode === 'CHAMPION' ? 1 : mode === 'MEDALS' ? 3 : Math.max(1, Number(createRoundForm.targetCount || 3))
  const tableCount = mode === 'CHAMPION' ? 1 : Math.max(1, Number(createRoundForm.tableCount || 1))
  const detail = await createNextRound(competition.value.id, {
    sourceRoundId: lastRound.id,
    roundName: nextRoundName.value,
    strategy: 'MANUAL',
    tableCount,
    targetMode: mode,
    targetCount,
    captainPublicIds: [],
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState(competition.value.rounds?.[competition.value.rounds.length - 1]?.id)
  activeTab.value = 'judges'
  allocationMode.value = 'judges'
  selectedEntryUuids.value = []
  createRoundDialogOpen.value = false
  ElMessage.success(mode === 'CHAMPION' ? '决赛轮草稿已创建，请安排桌长、参与评审和候选酒款' : `${nextRoundName.value}排序草稿已创建，请安排桌长和参与评审`)
}

function resetCreateRoundForm() {
  const options = createRoundTargetOptions.value
  const defaultOption = options.find((option) => option.value === 'MEDALS') || options[0]
  updateCreateRoundTargetMode(defaultOption?.value || 'TOP_N')
}

function updateCreateRoundTargetMode(mode) {
  const option = createRoundTargetOptions.value.find((item) => item.value === mode) || createRoundTargetOptions.value[0]
  createRoundForm.targetMode = option?.value || 'TOP_N'
  createRoundForm.targetCount = option?.fixedTargetCount || option?.defaultTargetCount || 3
  createRoundForm.tableCount = option?.fixedTableCount || createRoundForm.tableCount || 1
}

function buildEmptyRankings(count, mode = 'TOP3') {
  const labels = mode === 'MEDALS' ? ['金奖', '银奖', '铜奖'] : mode === 'CHAMPION' ? ['总冠军'] : ['第 1 名', '第 2 名', '第 3 名']
  return Array.from({ length: count }, (_, index) => ({ rank: index + 1, label: labels[index] || `第 ${index + 1} 名`, uuid: '' }))
}

function getRankingSlots(table) {
  if (table.rankings?.length) return table.rankings
  return buildEmptyRankings(Number(table.targetCount || 3))
}

function getFilledRankingCount(table) {
  return getRankingSlots(table).filter((slot) => slot.uuid).length
}

// 多组别奖牌桌的进度按组别合计（每组各自的金/银/铜），避免被并成一张名次表。
function resolveRankingGroupProgress(table) {
  const groups = table?.categoryRankings || []
  if (groups.length <= 1) {
    return { multiGroup: false, filled: getFilledRankingCount(table || {}), target: Number(table?.targetCount || 0), groups }
  }
  return {
    multiGroup: true,
    filled: groups.reduce((sum, group) => sum + Number(group.filledCount || 0), 0),
    target: groups.length * Number(table?.targetCount || 0),
    groups,
  }
}

function buildRoundDetailEntryDisplay(uuid) {
  if (!uuid) return { name: '待选择', meta: '尚未填入酒款' }
  const entry = entryLookup.value.get(uuid) || {}
  const code = entry.shortCode || uuid
  const category = entry.categoryName || entry.category || '-'
  return {
    name: entry.name || '未命名酒款',
    meta: `${code} · ${category}`,
  }
}

function setRankingSlot(tableId, rank, uuid) {
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  if (!table || !table.entryUuids.includes(uuid)) return
  if (!table.rankings?.length) {
    table.rankings = buildEmptyRankings(Number(table.targetCount || 3), table.targetMode)
  }
  table.rankings.forEach((slot) => {
    if (slot.uuid === uuid) slot.uuid = ''
  })
  const targetSlot = table.rankings.find((slot) => slot.rank === rank)
  if (targetSlot) targetSlot.uuid = uuid
}

function clearRankingSlot(tableId, rank) {
  const table = currentRoundTables.value.find((item) => item.id === tableId)
  const targetSlot = table?.rankings?.find((slot) => slot.rank === rank)
  if (targetSlot) targetSlot.uuid = ''
}

function submitRankingRound() {
  if (!currentRound.value || currentRound.value.type !== 'RANKING') return
  ElMessage.warning('排序结果需要由桌长在评审端提交')
}

function refreshAdvancedPoolFromRound(round) {
  if (!round || round.type !== 'RANKING') return
  const advancedUuids = new Set(
    round.tables.flatMap((table) => getRankingSlots(table).map((slot) => slot.uuid).filter(Boolean)),
  )
  roundEntryPool.value.forEach((entry) => {
    entry.advanced = advancedUuids.has(entry.uuid)
    if (entry.advanced) {
      const table = round.tables.find((item) => item.entryUuids.includes(entry.uuid))
      const slot = table ? getRankingSlots(table).find((item) => item.uuid === entry.uuid) : null
      entry.sourceTable = table?.name || ''
      entry.sourceResult = slot?.label || '晋级'
    }
  })
}

function buildAwardDrafts() {
  const latestRankingRound = [...rounds.value].reverse().find((round) => round.type === 'RANKING')
  const categories = [...new Set(roundEntryPool.value.map((entry) => entry.categoryName))]
  return categories.flatMap((category) => {
    const categoryEntries = roundEntryPool.value.filter((entry) => entry.categoryName === category && entry.advanced)
    const rankedUuid = latestRankingRound?.tables.flatMap((table) => getRankingSlots(table)).find((slot) => categoryEntries.some((entry) => entry.uuid === slot.uuid))?.uuid
    return ['金奖', '银奖', '铜奖'].map((slot, index) => ({ category, slot, uuid: index === 0 ? rankedUuid || categoryEntries[index]?.uuid : categoryEntries[index]?.uuid || '' }))
  }).filter((item) => item.uuid)
}

function getEntryAward(uuid) {
  const entry = roundEntryPool.value.find((item) => item.uuid === uuid)
  const awards = awardDrafts.value.filter((award) => award.uuid === uuid || (entry && award.beerEntryId === entry.id))
  return awards.map((award) => award.awardName).filter(Boolean).join(' / ')
}

function formatAwardStatus(award) {
  if (award.status === 'CONFIRMED') return '已确认'
  if (award.status === 'PUBLISHED') return '已发布至厂牌端'
  return '待确认'
}

function canEditAwardSelection(award) {
  return Boolean(award) && !resultsPublished.value && !isAwardConfirmedOrPublished(award)
}

function isAwardConfirmedOrPublished(award) {
  return ['CONFIRMED', 'PUBLISHED'].includes(award?.status)
}

function formatAwardEntryName(award) {
  const entry = resolveAwardEntry(award)
  if (!entry) return '待选择'
  return formatAwardEntryLabel(entry)
}

function resolveAwardEntry(award) {
  return roundEntryPool.value.find((item) => item.id === award?.beerEntryId)
    || competition.value?.entries?.find((item) => item.id === award?.beerEntryId)
    || null
}

function formatAwardScope(award) {
  if (award?.awardType === 'CHAMPION') return '全场总冠军'
  return award?.categoryName || '未分组'
}

function formatAwardEntryLabel(entry) {
  const beerName = entry?.name || entry?.style || entry?.uuid || '未命名酒款'
  const breweryName = entry?.breweryCompanyName || '未关联厂牌'
  return `${beerName} · ${breweryName}`
}

function awardEntryOptions(award) {
  if (award.awardType === 'CHAMPION') {
    const highestAwardByCategory = new Map()
    awardDrafts.value
      .filter((item) => item.awardType === 'MEDAL' && item.rankNo >= 1 && item.rankNo <= 3)
      .forEach((item) => {
        const categoryId = item.categoryId || resolveAwardEntry(item)?.categoryId
        const current = highestAwardByCategory.get(categoryId)
        if (!current || item.rankNo < current.rankNo) highestAwardByCategory.set(categoryId, item)
      })
    const highestAwardEntryIds = [...highestAwardByCategory.values()]
      .map((item) => item.beerEntryId)
      .filter(Boolean)
    const highestAwardEntries = roundEntryPool.value.filter((entry) => highestAwardEntryIds.includes(entry.id))
    const finalRound = rounds.value.find((round) => isTerminalRound(round))
    const finalistIds = finalRound
      ? new Set(finalRound.tables
          .flatMap((table) => table.entryUuids || [])
          .map((uuid) => roundEntryPool.value.find((entry) => entry.uuid === uuid)?.id)
          .filter(Boolean))
      : null
    // 总冠军只能从实际进入决赛轮的金奖中选择，未纳入决赛轮的组别不再出现在下拉列表。
    if (finalistIds) {
      return highestAwardEntries.filter((entry) => finalistIds.has(entry.id))
    }
    return highestAwardEntries.length ? highestAwardEntries : roundEntryPool.value.filter((entry) => entry.advanced)
  }
  return roundEntryPool.value.filter((entry) => !award.categoryId || entry.categoryId === award.categoryId)
}

function getEntryPath(uuid) {
  const parts = []
  rounds.value.forEach((round) => {
    const table = round.tables.find((item) => item.entryUuids.includes(uuid))
    if (!table) return
    if (round.type === 'SCORE') {
      const scoreResult = isFeedbackOnlyCompetition.value
        ? '诊断'
        : (roundEntryPool.value.find((entry) => entry.uuid === uuid)?.advanced ? '晋级' : '待定')
      parts.push(`${round.name} ${table.name} ${scoreResult}`)
    } else {
      const slot = getRankingSlots(table).find((item) => item.uuid === uuid)
      parts.push(`${round.name} ${table.name}${slot ? ` ${slot.label}` : ''}`)
    }
  })
  return parts.join(' -> ') || '-'
}

function openBusinessConfirm(config) {
  Object.assign(businessConfirm, {
    open: true,
    loading: false,
    action: '',
    kicker: '',
    title: '',
    copy: '',
    summary: [],
    confirmText: '确认',
    cancelText: '取消',
    loadingText: '处理中',
    tone: 'warning',
    reasonLabel: '',
    reasonPlaceholder: '',
    reason: '',
    reasonMaxLength: 255,
    boxNumberLabel: '',
    boxNumberPlaceholder: '输入或选择箱号',
    boxNumber: '',
    deadlineLabel: '',
    deadlineValue: '',
    deadlineRequired: false,
    payload: null,
    ...config,
  })
}

function closeBusinessConfirm() {
  if (businessConfirm.loading) return
  businessConfirm.open = false
}

function competitionSummaryItems(extra = []) {
  return [
    { label: '比赛', value: competition.value?.name || '-' },
    { label: '当前阶段', value: statusInfo.value?.label || competition.value?.status || '-' },
    ...extra,
  ]
}

function awardSummaryItems(extra = []) {
  return [
    { label: '奖项草稿', value: `${awardDrafts.value.length} 项` },
    { label: '组别奖项', value: `${medalAwards.value.length} 项` },
    { label: '总冠军', value: championAwards.value.some((award) => award.beerEntryId) ? '已选择' : '待选择' },
    ...extra,
  ]
}

async function confirmBusinessAction() {
  if (!businessConfirm.action || businessConfirmReasonInvalid.value || businessConfirmDeadlineInvalid.value) return
  businessConfirm.loading = true
  try {
    if (businessConfirm.action === 'publishResults') await runPublishResults()
    if (businessConfirm.action === 'generateAwards') await runGenerateAwards()
    if (businessConfirm.action === 'confirmAwards') await runConfirmAwards()
    if (businessConfirm.action === 'deleteCompetition') await runDeleteCompetition()
    if (businessConfirm.action === 'deleteDraftRound') await runDeleteCurrentDraftRound()
    if (businessConfirm.action === 'overrideRoundConfirmation') await runOverrideRoundScoreConfirmation()
    if (businessConfirm.action === 'prepareJudging') await runPrepareJudging()
    if (businessConfirm.action === 'reopenRegistration') await runReopenRegistration()
    if (businessConfirm.action === 'returnToSampleCheck') await runReturnToSampleCheck()
    if (businessConfirm.action === 'markStored') await runMarkEntryStored()
    if (businessConfirm.action === 'replaceCertificate') runChooseAwardCertificate(businessConfirm.payload?.award)
    if (businessConfirm.action === 'deleteCertificate') await runDeleteAwardCertificate(businessConfirm.payload?.award)
    if (businessConfirm.action === 'changeRoundJudgeMembers') await runChangeRoundJudgeMembers()
    if (businessConfirm.action === 'removeRoundTableEntry') await runRemoveRoundTableEntry()
    if (businessConfirm.action === 'addRoundTableEntry') await runAddRoundTableEntry()
    businessConfirm.open = false
  } finally {
    businessConfirm.loading = false
  }
}

async function publishResultsAction() {
  const feedbackOnly = isFeedbackOnlyCompetition.value
  openBusinessConfirm({
    action: 'publishResults',
    kicker: feedbackOnly ? '诊断发布' : '结果发布',
    title: feedbackOnly ? '确认发布诊断结果？' : '确认发布结果？',
    copy: feedbackOnly
      ? '发布后，厂商可查看评分、评语和桌长综合诊断，公开结果页会展示诊断名单。请确认首轮结果已经核对完成'
      : '发布后，厂牌端和公开结果页将展示获奖名单、奖项信息和已上传奖状，请确认奖项结果已经核对完成',
    summary: feedbackOnly
      ? competitionSummaryItems([
        { label: '诊断记录', value: `${feedbackFinalizedCount.value} / ${feedbackEntryCount.value} 款` },
        { label: '发布检查', value: `${resultChecks.value.filter((item) => item.done).length} / ${resultChecks.value.length}` },
      ])
      : competitionSummaryItems([
        { label: '奖项确认', value: `${resultChecks.value.filter((item) => item.done).length} / ${resultChecks.value.length}` },
        { label: '奖状', value: `${certificateUploadedCount.value} / ${certificateTotalCount.value}` },
      ]),
    confirmText: feedbackOnly ? '发布诊断结果' : '发布结果',
    loadingText: '发布中',
  })
}

async function runPrepareJudging() {
  if (canEditBaseJudgeTables.value) {
    const localTableCount = judgeTableForm.filter((table) => table.tableName?.trim()).length
    if (!localTableCount) {
      ElMessage.warning('请先在分桌分配中创建至少 1 张评审桌')
      activeTab.value = 'judges'
      return
    }
    // 默认评审桌只存在于本地表单，必须先落库，否则后端会以“评审桌未完成”阻断进入评审准备
    const needsFlush = isCurrentRoundAllocationDirty()
      || (competition.value?.judgeTables?.length ?? 0) === 0
    if (needsFlush) {
      const saved = await saveJudgeDraft({ silent: true, allowIncomplete: true })
      if (!saved) return
    }
  }
  const detail = await prepareCompetitionJudging(competition.value.id)
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  activeTab.value = 'judges'
  ElMessage.success('已进入评审准备')
}

async function runReopenRegistration() {
  const detail = await reopenCompetitionRegistration(competition.value.id, {
    reason: businessConfirm.reason.trim(),
    registrationDeadline: businessConfirm.deadlineValue ? toBackendDateTime(businessConfirm.deadlineValue) : null,
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  activeTab.value = 'baseInfo'
  ElMessage.success('报名窗口已恢复')
}

async function runReturnToSampleCheck() {
  const detail = await returnCompetitionToSampleCheck(competition.value.id, {
    reason: businessConfirm.reason.trim(),
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  activeTab.value = 'entries'
  ElMessage.success('已退回样品入库核对，请重新确认入库状态')
}

function prepareJudgingAction() {
  const storedCount = Number(competition.value?.entriesSummary?.stored || 0)
  const totalCount = Number(competition.value?.entriesSummary?.total || 0)
  const notStoredCount = Math.max(totalCount - storedCount, 0)
  const localTableCount = judgeTableForm.filter((table) => table.tableName?.trim()).length
  const judgeTableCount = canEditBaseJudgeTables.value
    ? localTableCount
    : (competition.value?.judgeTables?.length ?? 0)
  openBusinessConfirm({
    action: 'prepareJudging',
    kicker: '评审准备',
    title: '确认进入评审准备中？',
    copy: notStoredCount > 0
      ? `本次将按 ${storedCount} 款已入库酒款安排评审；另有 ${notStoredCount} 款尚未入库，不会进入首轮。若后续需要补充，请先退回样品入库核对`
      : '进入后将按已入库酒款和评审配置安排首轮；若后续需要补充，请先退回样品入库核对',
    summary: competitionSummaryItems([
      { label: '进入评审', value: `${storedCount} 款` },
      { label: '未入库', value: `${notStoredCount} 款` },
      { label: '评审桌', value: `${judgeTableCount} 张` },
      {
        label: '评分表',
        value: `${new Set((competition.value?.scoreConfigs || []).map((config) => Number(config.categoryId || 0))).size} 套`,
      },
    ]),
    confirmText: '进入评审准备中',
    loadingText: '处理中',
  })
}

function reopenRegistrationAction() {
  const oldDeadline = competition.value?.registrationDeadline
  const deadlineExpired = !oldDeadline || (parseDateTime(oldDeadline) || 0) <= Date.now()
  openBusinessConfirm({
    action: 'reopenRegistration',
    kicker: '报名恢复',
    title: '确认重新开放报名？',
    copy: '重新开放后，厂牌端会恢复本场比赛的报名入口，请确认报名截止时间和现场安排仍然匹配',
    summary: competitionSummaryItems([
      { label: '当前截止', value: oldDeadline ? formatDateTime(oldDeadline) : '未设置' },
      { label: '报名酒款', value: `${competition.value?.entriesSummary?.total ?? 0} 款` },
    ]),
    reasonLabel: '操作原因',
    reasonPlaceholder: '例如：误点截止报名，现场确认继续开放',
    reasonMaxLength: 120,
    deadlineLabel: deadlineExpired ? '新的报名截止时间' : '新的报名截止时间（可选）',
    deadlineValue: deadlineExpired ? '' : toInputDateTime(oldDeadline),
    deadlineRequired: deadlineExpired,
    confirmText: '重新开放报名',
    loadingText: '恢复中',
  })
}

function returnToSampleCheckAction() {
  openBusinessConfirm({
    action: 'returnToSampleCheck',
    kicker: '阶段退回',
    title: '确认退回样品入库核对？',
    copy: '退回后，比赛回到报名截止后的核对状态；已有首轮草稿会保留，发布前请重新核对入库酒款和分桌',
    summary: competitionSummaryItems([
      { label: '已入库酒款', value: `${competition.value?.entriesSummary?.stored ?? 0} 款` },
      { label: '首轮草稿', value: firstRoundCreated.value ? '已保留' : '未创建' },
    ]),
    reasonLabel: '退回原因',
    reasonPlaceholder: '例如：发现仍有样品入库状态需要核对',
    reasonMaxLength: 120,
    confirmText: '退回样品入库核对',
    loadingText: '退回中',
  })
}

async function runPublishResults() {
  const detail = await publishCompetitionResults(competition.value.id)
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  ElMessage.success(isFeedbackOnlyCompetition.value ? '诊断结果已发布' : '结果已发布')
}

async function downloadScoringData() {
  if (!competition.value?.id) return
  const blob = await exportCompetitionScoringData(competition.value.id)
  downloadBlob(blob, `${competition.value.name || '比赛'}-评分数据.xlsx`)
}

async function exportScoreConfigsToExcel() {
  if (!competition.value?.id || exportingScoreConfigs.value) return
  exportingScoreConfigs.value = true
  try {
    const blob = await exportScoreConfigs(competition.value.id)
    downloadBlob(blob, `${competition.value.name || '比赛'}-评分表配置.xlsx`)
  } finally {
    exportingScoreConfigs.value = false
  }
}

async function chooseAwardCertificate(award) {
  if (!award?.id) {
    ElMessage.warning('请先确认奖项后再上传奖状')
    return
  }
  if (!canUploadAwardCertificate(award)) {
    ElMessage.warning('请先确认奖项后再上传奖状')
    return
  }
  if (award.status === 'PUBLISHED' && award.certificateUploaded) {
    openBusinessConfirm({
      action: 'replaceCertificate',
      kicker: '奖状变更',
      title: '确认更换已发布奖状？',
      copy: '更换后，厂牌端下载到的奖状会同步变化，请确认新文件已经核对无误',
      summary: awardSummaryItems([
        { label: '奖项', value: award.awardName || formatAwardScope(award) },
        { label: '当前文件', value: award.certificateFilename || '已上传' },
      ]),
      confirmText: '更换奖状',
      loadingText: '处理中',
      payload: { award },
    })
    return
  }
  runChooseAwardCertificate(award)
}

function runChooseAwardCertificate(award) {
  if (!award) return
  certificateTargetAward.value = award
  if (awardCertificateInput.value) {
    awardCertificateInput.value.value = ''
    awardCertificateInput.value.click()
  }
}

async function handleAwardCertificateSelected(event) {
  const input = event.target
  const file = input.files?.[0]
  const award = certificateTargetAward.value
  certificateTargetAward.value = null
  if (!file || !award) return
  if (!isAwardCertificateFile(file)) {
    ElMessage.warning('奖状文件仅支持 PDF、PNG、JPG 格式')
    input.value = ''
    return
  }
  setCertificateActionBusy(award.id, true)
  try {
    const updated = await uploadAwardCertificate(competition.value.id, award.id, file)
    Object.assign(award, updated)
    ElMessage.success('奖状已上传')
  } finally {
    setCertificateActionBusy(award.id, false)
    input.value = ''
  }
}

function openCertificatePreview(blob, tab) {
  const url = window.URL.createObjectURL(blob)
  if (tab) {
    tab.location.replace(url)
  } else {
    window.open(url, '_blank', 'noopener')
  }
  window.setTimeout(() => window.URL.revokeObjectURL(url), 120000)
}

async function previewAwardCertificate(award) {
  if (!award?.id) return
  // 同步打开空白页，避免等待接口后浏览器把新窗口当成非用户操作拦截
  const tab = window.open('', '_blank')
  setCertificateActionBusy(award.id, true)
  try {
    const ticket = await fetchAwardCertificateTicket(competition.value.id, award.id).catch(() => null)
    if (ticket?.direct && ticket.url) {
      try {
        // OSS 默认域名会给 PDF 加 attachment，先取回字节再本地预览
        const response = await fetch(ticket.url, { mode: 'cors', credentials: 'omit' })
        if (!response.ok) {
          throw new Error(`OSS ${response.status}`)
        }
        openCertificatePreview(await response.blob(), tab)
        return
      } catch {
        // 直连失败时回退到应用内下载
      }
    }

    // 本地存储、签名失败或直连失败时继续走原下载接口
    const blob = await downloadAwardCertificate(competition.value.id, award.id)
    openCertificatePreview(blob, tab)
  } catch {
    if (tab) tab.close()
  } finally {
    setCertificateActionBusy(award.id, false)
  }
}

async function deleteAwardCertificateAction(award) {
  if (!award?.id) return
  const message = award.status === 'PUBLISHED'
    ? '删除后，厂牌端将不能下载这份奖状'
    : '删除后，这个奖项将回到未上传奖状状态'
  openBusinessConfirm({
    action: 'deleteCertificate',
    kicker: '奖状删除',
    title: '确认删除奖状？',
    copy: message,
    summary: awardSummaryItems([
      { label: '奖项', value: award.awardName || formatAwardScope(award) },
      { label: '文件', value: award.certificateFilename || '已上传' },
    ]),
    confirmText: '删除奖状',
    loadingText: '删除中',
    payload: { award },
  })
}

async function runDeleteAwardCertificate(award) {
  if (!award?.id) return
  setCertificateActionBusy(award.id, true)
  try {
    await deleteAwardCertificate(competition.value.id, award.id)
    Object.assign(award, {
      certificateUploaded: false,
      certificateFilename: null,
      certificateUploadedAt: null,
      certificateDownloadUrl: null,
    })
    ElMessage.success('奖状已删除')
  } finally {
    setCertificateActionBusy(award.id, false)
  }
}

function canUploadAwardCertificate(award) {
  return ['CONFIRMED', 'PUBLISHED'].includes(award?.status)
}

function isCertificateActionBusy(award) {
  return certificateActionIds.value.has(award?.id)
}

function setCertificateActionBusy(awardId, busy) {
  const next = new Set(certificateActionIds.value)
  if (busy) next.add(awardId)
  else next.delete(awardId)
  certificateActionIds.value = next
}

function isAwardCertificateFile(file) {
  const allowedTypes = ['application/pdf', 'image/png', 'image/jpeg']
  const allowedExtensions = ['.pdf', '.png', '.jpg', '.jpeg']
  const filename = file.name?.toLowerCase() || ''
  return allowedTypes.includes(file.type) || allowedExtensions.some((extension) => filename.endsWith(extension))
}

function downloadBlob(blob, fileName) {
  const url = window.URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  document.body.removeChild(link)
  window.URL.revokeObjectURL(url)
}

async function generateAwardsAction() {
  openBusinessConfirm({
    action: 'generateAwards',
    kicker: '奖项生成',
    title: awardDrafts.value.length ? '确认重新生成获奖名单？' : '确认生成获奖名单？',
    copy: awardDrafts.value.length
      ? '将按已锁定的轮次结果重新生成奖项草稿，当前未确认的选择可能会被覆盖，生成后仍可在确认前调整'
      : '将按已锁定的轮次结果生成奖项草稿，生成后可在确认获奖名单前继续核对和调整',
    summary: competitionSummaryItems([
      { label: '决赛轮', value: finalRoundLocked.value ? '已锁定' : '未锁定' },
      { label: '现有草稿', value: `${awardDrafts.value.length} 项` },
    ]),
    confirmText: awardDrafts.value.length ? '重新生成' : '生成名单',
    loadingText: '生成中',
  })
}

async function runGenerateAwards() {
  await generateCompetitionAwards(competition.value.id)
  await loadDetail()
  activeTab.value = 'results'
  ElMessage.success('奖项草稿已生成')
}

async function confirmAwardsAction() {
  openBusinessConfirm({
    action: 'confirmAwards',
    kicker: '奖项确认',
    title: '确认获奖名单？',
    copy: '确认后，获奖名单将进入正式结果流程，并用于奖状上传和最终发布，请确认总冠军和组别奖项已经核对无误',
    summary: awardSummaryItems([
      { label: '可确认奖项', value: `${confirmableAwardDrafts.value.length} 项` },
    ]),
    confirmText: '确认获奖名单',
    loadingText: '确认中',
  })
}

async function runConfirmAwards() {
  const awards = confirmableAwardDrafts.value.map((award) => ({
    id: award.id,
    categoryId: award.categoryId,
    beerEntryId: award.beerEntryId,
    awardRuleId: award.awardRuleId,
    awardType: award.awardType,
    awardName: award.awardName,
    rankNo: award.rankNo,
    sourceRoundId: award.sourceRoundId,
    sourceRoundTableId: award.sourceRoundTableId,
    sourceResultId: award.sourceResultId,
  }))
  await confirmCompetitionAwards(competition.value.id, { awards })
  await loadDetail()
  activeTab.value = 'results'
  ElMessage.success('奖项已确认')
}

function openAdminEntries() {
  router.push({ path: '/admin/entries', query: { competitionId: competition.value.id } })
}

function openCanceledEntries() {
  router.push({ path: '/admin/entries', query: { competitionId: competition.value.id, status: 'CANCELED' } })
}

function openAdminEntry(entry) {
  router.push({ path: '/admin/entries', query: { competitionId: competition.value.id, entryId: entry.id } })
}

async function runMarkEntryStored() {
  const entryId = businessConfirm.payload?.entryId
  if (!entryId) return
  await markEntryStored(entryId, {
    boxNumber: String(businessConfirm.boxNumber || '').trim() || null,
  })
  await loadDetail()
  ElMessage.success('样品已确认入库')
}

async function markEntryStoredAction(entry) {
  if (isRefundedEntry(entry)) return
  await loadEntryPool()
  openBusinessConfirm({
    action: 'markStored',
    kicker: '样品入库',
    title: '确认样品入库？',
    copy: `确认「${entry.name || entry.shortCode || entry.uuid}」已经到场并完成入库后，该酒款会进入后续分桌和评审准备流程`,
    summary: [
      { label: '酒款', value: entry.name || entry.shortCode || entry.uuid || '-' },
      { label: '短编号', value: entry.shortCode || '-' },
      { label: '当前状态', value: entryLatestProgress(entry).label },
    ],
    boxNumberLabel: '箱号（选填）',
    boxNumber: entry.boxNumber || '',
    confirmText: '确认入库',
    loadingText: '入库中',
    payload: { entryId: entry.id },
  })
}

function addEntryField() {
  entryFieldForm.push({
    localId: `new-field-${Date.now()}`,
    fieldKey: createEntryFieldKey(),
    fieldLabel: '',
    fieldType: 'text',
    helpText: '',
    options: [],
    required: false,
    visibleToJudges: true,
  })
}

function addFieldOption(field) {
  field.options ||= []
  field.options.push('')
}

function moveFieldOption(field, index, offset) {
  const target = index + offset
  if (target < 0 || target >= field.options.length) return
  const [item] = field.options.splice(index, 1)
  field.options.splice(target, 0, item)
}

function createEntryFieldKey() {
  return `custom_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`
}

function addJudgeTable() {
  if (!canEditBaseJudgeTables.value) return
  const code = String.fromCharCode(65 + judgeTableForm.length)
  const table = { localId: `new-table-${Date.now()}`, tableName: `${code}桌`, captainCount: 0, professionalCount: 0, crossCount: 0 }
  judgeTableForm.push(table)
  selectedTableLocalId.value = table.localId
  markRoundAllocationDirty()
}

function removeItem(list, index) {
  list.splice(index, 1)
}

function addBaseFeeTier() {
  const last = baseForm.feeTiers[baseForm.feeTiers.length - 1]
  baseForm.feeTiers.push({ startQuantity: (Number(last?.startQuantity) || 1) + 2, price: '' })
}

async function removeJudgeTable(index) {
  if (!canEditBaseJudgeTables.value) return
  const table = judgeTableForm[index]
  if (!table) return
  const affected = assignmentsForTable(table)
  const tableLabel = table.tableName || '未命名评审桌'
  if (!affected.length) {
    try {
      await ElMessageBox.confirm(`确认删除「${tableLabel}」？`, '删除评审桌', {
        confirmButtonText: '删除',
        cancelButtonText: '取消',
        type: 'warning',
      })
    } catch {
      return
    }
    removeBaseJudgeTable(table)
    return
  }
  const names = affected.map((assignment) => getJudge(assignment.judgePublicId)?.name || '未知评审')
  const otherTables = judgeTableForm.filter((item) => item.localId !== table.localId)
  let moveToOther = false
  try {
    await ElMessageBox.confirm(
      `「${tableLabel}」上有 ${names.length} 位评审：${names.join('、')}。`,
      '删除评审桌',
      otherTables.length
        ? { confirmButtonText: '回到未分配并删除', cancelButtonText: '移到其他桌', distinguishCancelAndClose: true, type: 'warning' }
        : { confirmButtonText: '回到未分配并删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch (action) {
    if (!otherTables.length || action !== 'cancel') return
    moveToOther = true
  }
  if (!moveToOther) {
    removeBaseJudgeTable(table)
    return
  }
  const target = otherTables[0]
  affected.forEach((assignment) => {
    assignment.tableLocalId = target.localId
  })
  removeBaseJudgeTable(table)
  ElMessage.success(`${names.length} 位评审已移到${target.tableName || '其他桌'}，请核对桌长设置`)
}

function removeBaseJudgeTable(table) {
  const index = judgeTableForm.findIndex((item) => item.localId === table.localId)
  if (index >= 0) judgeTableForm.splice(index, 1)
  for (let i = judgeAssignmentForm.length - 1; i >= 0; i -= 1) {
    if (judgeAssignmentForm[i].tableLocalId === table.localId) judgeAssignmentForm.splice(i, 1)
  }
  selectedTableLocalId.value = judgeTableForm[0]?.localId || null
  markRoundAllocationDirty()
}

function updateBaseJudgeTableName(tableLocalId, value, options = {}) {
  if (!canEditBaseJudgeTables.value) return
  const table = judgeTableForm.find((item) => item.localId === tableLocalId)
  if (!table) return
  const nextName = options.commit ? String(value || '').trim() : String(value || '')
  if (table.tableName === nextName && !options.commit) return
  table.tableName = nextName
  markRoundAllocationDirty({ schedule: Boolean(options.commit) })
  if (!options.commit) clearRoundTableNameAutoSave()
}

function assignmentsForTable(table, role) {
  return judgeAssignmentForm.filter((assignment) => assignment.tableLocalId === table.localId && (!role || assignment.role === role))
}

function selectAssignmentTarget(table, role) {
  selectedTableLocalId.value = table.localId
  selectedRole.value = role
}

function pushBaseAssignment(judge, table, role) {
  const assignment = {
    localId: `assignment-${Date.now()}-${judge.publicId}`,
    tableLocalId: table.localId,
    judgePublicId: judge.publicId,
    role,
  }
  judgeAssignmentForm.push(assignment)
  markRoundAllocationDirty()
  return assignment
}

async function addJudgeToTarget(judge) {
  if (!canEditBaseJudgeTables.value) return
  const targetTable = selectedTable.value
  const targetRole = selectedRole.value
  if (!targetTable) {
    ElMessage.warning('请先选择要加入的基础桌')
    return
  }
  if (!isJudgeActive(judge)) {
    ElMessage.warning('停用评审不能加入本场比赛')
    return
  }
  if (targetRole === 'CAPTAIN') {
    const currentCaptain = assignmentsForTable(targetTable, 'CAPTAIN')[0]
    if (currentCaptain && currentCaptain.judgePublicId !== judge.publicId) {
      ElMessage.warning('该桌已有桌长，请先移除当前桌长再加入')
      return
    }
  }
  const targetLabel = `${targetTable.tableName || '未命名评审桌'} · ${roleLabels[targetRole] || targetRole}`
  const existing = judgeAssignmentForm.find((assignment) => assignment.judgePublicId === judge.publicId)
  if (existing) {
    if (existing.tableLocalId === targetTable.localId && existing.role === targetRole) {
      ElMessage.info(`${judge.name}已在${targetLabel}`)
      return
    }
    try {
      await ElMessageBox.confirm(
        `${judge.name}将从${getJudgeAssignmentSummary(judge.publicId) || '未分配'}移到${targetLabel}，原位置会空出。`,
        '调整评审位置',
        { confirmButtonText: '确认移动', cancelButtonText: '取消', type: 'warning' },
      )
    } catch {
      return
    }
    existing.tableLocalId = targetTable.localId
    existing.role = targetRole
    markRoundAllocationDirty()
    ElMessage.success(`${judge.name}已移动到${targetLabel}`)
    return
  }
  pushBaseAssignment(judge, targetTable, targetRole)
}

function removeAssignment(assignment) {
  if (!canEditBaseJudgeTables.value) return
  const index = judgeAssignmentForm.findIndex((item) => item.localId === assignment.localId)
  if (index >= 0) {
    judgeAssignmentForm.splice(index, 1)
    markRoundAllocationDirty()
  }
}

function countAssignedRole(role) {
  return judgeAssignmentForm.filter((assignment) => assignment.role === role).length
}

function startJudgeDrag(judge) {
  const canDragRoundJudge = (currentRound.value?.status === 'DRAFT' || isLiveRoundMemberChange())
    && usesRoundJudgePoolForCurrentRound()
  if (!canDragRoundJudge && !canEditBaseJudgeTables.value) return
  if (!isJudgeActive(judge)) return
  draggingItem.value = { type: 'judge', judgePublicId: judge.publicId }
}

function startAssignmentDrag(assignment) {
  if (!canEditBaseJudgeTables.value) return
  draggingItem.value = { type: 'assignment', localId: assignment.localId, judgePublicId: assignment.judgePublicId }
}

function clearDrag() {
  draggingItem.value = null
}

function dropOnRole(table, role) {
  if (!canEditBaseJudgeTables.value || !draggingItem.value) return
  selectedTableLocalId.value = table.localId
  selectedRole.value = role
  if (draggingItem.value.type === 'assignment') {
    const assignment = judgeAssignmentForm.find((item) => item.localId === draggingItem.value.localId)
    if (assignment) {
      assignment.tableLocalId = table.localId
      assignment.role = role
      markRoundAllocationDirty()
    }
    clearDrag()
    return
  }
  const judge = getJudge(draggingItem.value.judgePublicId)
  if (judge) addJudgeToTarget(judge)
  clearDrag()
}

function tableValidationIssues(table) {
  const issues = []
  const tableLabel = table.tableName || '未命名基础桌'
  const captainCount = assignmentsForTable(table, 'CAPTAIN').length
  const totalCount = assignmentsForTable(table).length
  if (!table.tableName?.trim()) issues.push('基础桌名称不能为空')
  if (captainCount === 0) issues.push(`${tableLabel}缺少桌长`)
  if (captainCount > 1) issues.push(`${tableLabel}有 ${captainCount} 名桌长`)
  if (totalCount === 0) issues.push(`${tableLabel}尚未分配评审`)
  const disabledCount = countDisabledJudges(assignmentsForTable(table).map((assignment) => assignment.judgePublicId))
  if (disabledCount) issues.push(`${tableLabel}有 ${disabledCount} 位评审已停用，请替换或移除`)
  return issues
}

function countDisabledJudges(judgePublicIds) {
  return [...new Set(judgePublicIds.filter(Boolean))]
    .map((publicId) => getJudge(publicId))
    .filter((judge) => judge && !isJudgeActive(judge))
    .length
}

function getJudgeAssignmentSummary(judgePublicId) {
  const assignment = judgeAssignmentForm.find((item) => item.judgePublicId === judgePublicId)
  if (!assignment) return ''
  const table = judgeTableForm.find((item) => item.localId === assignment.tableLocalId)
  const roleLabel = roleLabels[assignment.role] || assignment.role
  return [table?.tableName, roleLabel].filter(Boolean).join(' · ')
}

function getJudge(judgePublicId) {
  const judge = judgePool.value.find((item) => item.publicId === judgePublicId)
  if (judge) return judge
  const assignment = judgeAssignmentForm.find((item) => item.judgePublicId === judgePublicId)
  return assignment?.judgeName
    ? { publicId: judgePublicId, name: assignment.judgeName, qualification: assignment.qualification, status: 1 }
    : null
}

function getJudgeInitial(name) {
  return name?.trim()?.slice(0, 1) || '评'
}

function isJudgeActive(judge) {
  const status = String(judge?.status ?? '').trim().toUpperCase()
  const statusLabel = String(judge?.statusLabel || '').trim()
  return status === '1'
    || status === 'ACTIVE'
    || statusLabel === '启用'
    || statusLabel === '已启用'
}

function isAssigned(judgePublicId) {
  return judgeAssignmentForm.some((assignment) => assignment.judgePublicId === judgePublicId)
}

function inferJudgeRoles(judge) {
  const qualification = `${judge.qualification || ''}${judge.name || ''}`.toLowerCase()
  const roles = []
  if (qualification.includes('桌长') || qualification.includes('bjcp') || qualification.includes('captain')) roles.push('CAPTAIN')
  if (qualification.includes('专业') || qualification.includes('酿酒') || qualification.includes('bjcp') || qualification.includes('judge')) roles.push('PROFESSIONAL')
  if (qualification.includes('跨界') || qualification.includes('媒体') || qualification.includes('餐饮') || qualification.includes('大众')) roles.push('CROSS')
  return roles.length ? roles : ['PROFESSIONAL']
}

async function saveJudgeDraft(options = {}) {
  if (!canEditBaseJudgeTables.value) {
    if (!options.silent) ElMessage.warning('首轮已生成，基础评审桌已锁定')
    return false
  }
  if (validationIssues.value.length && !options.allowIncomplete) {
    ElMessage.warning(`还有 ${validationIssues.value.length} 项评审配置需要处理`)
    return false
  }
  const assignmentDraft = judgeAssignmentForm
    .map((assignment) => ({
      tableName: judgeTableForm.find((table) => table.localId === assignment.tableLocalId)?.tableName,
      judgePublicId: assignment.judgePublicId,
      role: assignment.role,
    }))
    .filter((assignment) => assignment.tableName?.trim())
  let detail = await updateCompetitionJudgeTables(competition.value.id, {
    items: judgeTableForm.filter((table) => table.tableName).map((table) => ({ tableName: table.tableName })),
  })
  const tableByName = new Map((detail.judgeTables || []).map((table) => [table.tableName, table]))
  const items = assignmentDraft
    .map((assignment) => ({
      tableId: tableByName.get(assignment.tableName)?.id,
      judgePublicId: assignment.judgePublicId,
      role: assignment.role,
    }))
    .filter((assignment) => assignment.tableId)
  await updateCompetitionJudgeAssignments(competition.value.id, { items })
  detail = await fetchCompetitionDetail(competition.value.id)
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  if (!options.silent) ElMessage.success('评审人员已保存')
  return true
}

async function saveCurrentJudgeDraft() {
  markRoundAllocationDirty({ schedule: false })
  const saved = await autoSaveAllocationDraft('judges')
  if (saved) ElMessage.success('评审人员已保存')
}

async function saveBaseInfo() {
  if (!baseForm.description) {
    ElMessage.warning('请填写赛事简介')
    return
  }
  if (baseForm.rulesUrl && !isValidHttpUrl(baseForm.rulesUrl)) {
    ElMessage.warning('参赛细则链接必须以 http:// 或 https:// 开头')
    return
  }
  if (!baseForm.name || !baseForm.competitionDate || !baseForm.registrationDeadline) {
    ElMessage.warning('请补齐比赛名称、比赛日期和报名截止时间')
    return
  }
  const earlyBirdEnabled = Boolean(baseForm.earlyBirdEnabled)
  const hasEarlyBirdFee = baseForm.earlyBirdFee !== '' && baseForm.earlyBirdFee !== null && baseForm.earlyBirdFee !== undefined
  const hasEarlyBirdDeadline = Boolean(baseForm.earlyBirdDeadline)
  if (earlyBirdEnabled && (!hasEarlyBirdFee || !hasEarlyBirdDeadline)) {
    ElMessage.warning('请填写早鸟价和早鸟截止时间')
    return
  }
  if (earlyBirdEnabled) {
    if (Number(baseForm.earlyBirdFee) > Number(baseForm.entryFee || 0)) {
      ElMessage.warning('早鸟价不能高于报名费')
      return
    }
    const start = parseDateTime(baseForm.registrationStart)
    const earlyDeadline = parseDateTime(baseForm.earlyBirdDeadline)
    const registrationDeadline = parseDateTime(baseForm.registrationDeadline)
    if ((start && earlyDeadline <= start) || (registrationDeadline && earlyDeadline > registrationDeadline)) {
      ElMessage.warning('早鸟价截止时间需在报名窗口内')
      return
    }
  }
  const invalidPromotion = promotionIssue(baseForm)
  if (editable.value.basePrice && invalidPromotion) {
    ElMessage.warning(invalidPromotion)
    return
  }
  if (editable.value.basePrice && baseForm.tierPricingEnabled) {
    const invalidTierIndex = baseForm.feeTiers.findIndex((tier, index) => Boolean(feeTierIssue(tier, index, baseForm.feeTiers, baseForm.entryFee)))
    if (invalidTierIndex >= 0) {
      ElMessage.warning(`第 ${invalidTierIndex + 1} 档：${feeTierIssue(baseForm.feeTiers[invalidTierIndex], invalidTierIndex, baseForm.feeTiers, baseForm.entryFee)}`)
      return
    }
  }
  const pendingRefundApprovalMode = baseForm.refundApprovalMode
  const hadPendingRefundPolicyChange = refundPolicyDirty.value
  const detail = await updateCompetitionBaseInfo(competition.value.id, {
    name: baseForm.name,
    code: baseForm.code,
    competitionDate: baseForm.competitionDate,
    brewType: baseForm.brewType,
    registrationStart: toBackendDateTime(baseForm.registrationStart),
    registrationDeadline: toBackendDateTime(baseForm.registrationDeadline),
    entryFee: Number(baseForm.entryFee || 0),
    earlyBirdFee: earlyBirdEnabled ? Number(baseForm.earlyBirdFee) : null,
    earlyBirdDeadline: earlyBirdEnabled ? toBackendDateTime(baseForm.earlyBirdDeadline) : null,
    tierPricingEnabled: baseForm.tierPricingEnabled,
    ...promotionPayload(baseForm),
    feeTiers: baseForm.tierPricingEnabled ? baseForm.feeTiers.map(({ startQuantity, price }) => ({ startQuantity: Number(startQuantity), price: Number(price) })) : [],
    description: baseForm.description,
    rulesUrl: baseForm.rulesUrl || null,
    deliveryMethod: baseForm.deliveryMethod,
    sampleArrivalStart: toBackendDateTime(baseForm.sampleArrivalStart),
    sampleArrivalDeadline: toBackendDateTime(baseForm.sampleArrivalDeadline),
    sampleQuantityNote: baseForm.sampleQuantityNote,
    deliveryRecipient: baseForm.deliveryRecipient,
    deliveryPhone: baseForm.deliveryPhone,
    deliveryAddress: baseForm.deliveryAddress,
    deliveryNote: baseForm.deliveryNote,
    logisticsVisibility: baseForm.logisticsVisibility,
  })
  competition.value = normalizeDetail(detail)
  resetForms()
  if (hadPendingRefundPolicyChange) baseForm.refundApprovalMode = pendingRefundApprovalMode
  applyRoundState()
  ElMessage.success('基础信息已保存')
}

async function saveRefundPolicy() {
  if (!competition.value?.refundPolicyEditable || !refundPolicyDirty.value || refundPolicySaving.value) return
  refundPolicySaving.value = true
  try {
    const detail = await updateCompetitionRefundPolicy(competition.value.id, {
      refundApprovalMode: baseForm.refundApprovalMode,
    })
    competition.value = normalizeDetail(detail)
    baseForm.refundApprovalMode = competition.value.refundApprovalMode || 'AUTO_APPROVE'
    ElMessage.success('退款设置已保存')
  } finally {
    refundPolicySaving.value = false
  }
}

function addSponsor() {
  const index = sponsorForm.length
  sponsorForm.push({
    localId: `sponsor-new-${Date.now()}-${index}`,
    tierLabel: index === 0 ? '主办方' : '赞助商',
    sponsorName: '',
    logoAssetId: null,
    logoUrl: '',
    sortOrder: index,
    featured: index < 2,
    enabled: true,
    uploading: false,
  })
}

function removeSponsor(index) {
  sponsorForm.splice(index, 1)
}

function setSponsorLogoInputRef(el, localId) {
  if (!localId) return
  if (el) sponsorLogoInputRefs.set(localId, el)
  else sponsorLogoInputRefs.delete(localId)
}

function triggerSponsorLogoInput(localId) {
  sponsorLogoInputRefs.get(localId)?.click()
}

async function handleSponsorLogoChange(event, sponsor) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file || !competition.value?.id) return
  if (!['image/jpeg', 'image/png', 'image/webp'].includes(file.type)) {
    ElMessage.warning('Logo 仅支持 JPG、PNG、WebP 图片')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.warning('Logo 图片不能超过 5MB')
    return
  }
  openSponsorLogoCrop(file, sponsor)
}

function openSponsorLogoCrop(file, sponsor) {
  closeSponsorLogoCrop()
  sponsorLogoCrop.open = true
  sponsorLogoCrop.sponsor = sponsor
  sponsorLogoCrop.file = file
  sponsorLogoCrop.previewUrl = URL.createObjectURL(file)
  sponsorLogoCrop.imageWidth = 0
  sponsorLogoCrop.imageHeight = 0
  sponsorLogoCrop.scale = 1
  sponsorLogoCrop.x = 0
  sponsorLogoCrop.y = 0
  sponsorLogoCrop.dragging = false
  sponsorLogoCrop.uploading = false
}

function closeSponsorLogoCrop() {
  if (sponsorLogoCrop.previewUrl) URL.revokeObjectURL(sponsorLogoCrop.previewUrl)
  sponsorLogoCrop.open = false
  sponsorLogoCrop.sponsor = null
  sponsorLogoCrop.file = null
  sponsorLogoCrop.previewUrl = ''
  sponsorLogoCrop.dragging = false
  sponsorLogoCrop.uploading = false
}

function cancelSponsorLogoCrop() {
  if (sponsorLogoCrop.uploading) return
  closeSponsorLogoCrop()
}

function handleSponsorLogoPreviewLoad(event) {
  sponsorLogoCrop.imageWidth = event.target.naturalWidth || 1
  sponsorLogoCrop.imageHeight = event.target.naturalHeight || 1
  resetSponsorLogoCrop()
}

function resetSponsorLogoCrop() {
  sponsorLogoCrop.scale = 1
  sponsorLogoCrop.x = 0
  sponsorLogoCrop.y = 0
}

function startSponsorLogoDrag(event) {
  if (!sponsorLogoCrop.previewUrl || sponsorLogoCrop.uploading) return
  sponsorLogoCrop.dragging = true
  sponsorLogoCrop.dragStartX = event.clientX
  sponsorLogoCrop.dragStartY = event.clientY
  sponsorLogoCrop.startX = sponsorLogoCrop.x
  sponsorLogoCrop.startY = sponsorLogoCrop.y
  event.currentTarget.setPointerCapture?.(event.pointerId)
}

function moveSponsorLogoDrag(event) {
  if (!sponsorLogoCrop.dragging) return
  const bounds = event.currentTarget.getBoundingClientRect()
  const deltaXPercent = ((event.clientX - sponsorLogoCrop.dragStartX) / bounds.width) * 100
  const deltaYPercent = ((event.clientY - sponsorLogoCrop.dragStartY) / bounds.height) * 100
  sponsorLogoCrop.x = sponsorLogoCrop.startX + deltaXPercent
  sponsorLogoCrop.y = sponsorLogoCrop.startY + deltaYPercent
  clampSponsorLogoCropOffset()
}

function endSponsorLogoDrag(event) {
  if (!sponsorLogoCrop.dragging) return
  sponsorLogoCrop.dragging = false
  event.currentTarget.releasePointerCapture?.(event.pointerId)
}

function zoomSponsorLogoCrop(event) {
  if (!sponsorLogoCrop.previewUrl || sponsorLogoCrop.uploading) return
  const nextScale = sponsorLogoCrop.scale + (event.deltaY > 0 ? -0.08 : 0.08)
  sponsorLogoCrop.scale = Math.min(3, Math.max(1, Number(nextScale.toFixed(2))))
  clampSponsorLogoCropOffset()
}

function clampSponsorLogoCropOffset() {
  const { maxX, maxY } = sponsorLogoCropGeometry.value
  sponsorLogoCrop.x = Math.min(maxX, Math.max(-maxX, Number(sponsorLogoCrop.x) || 0))
  sponsorLogoCrop.y = Math.min(maxY, Math.max(-maxY, Number(sponsorLogoCrop.y) || 0))
}

async function confirmSponsorLogoCrop() {
  if (!sponsorLogoCrop.sponsor || !competition.value?.id) return
  const targetSponsor = sponsorLogoCrop.sponsor
  sponsorLogoCrop.uploading = true
  targetSponsor.uploading = true
  try {
    const croppedFile = await buildSponsorLogoCropFile()
    const uploaded = await uploadCompetitionSponsorLogo(competition.value.id, croppedFile)
    targetSponsor.logoAssetId = uploaded.fileAssetId
    targetSponsor.logoUrl = uploaded.publicUrl
    ElMessage.success('Logo 已上传')
    closeSponsorLogoCrop()
  } catch (error) {
    ElMessage.error(error?.message || 'Logo 上传失败')
  } finally {
    targetSponsor.uploading = false
    sponsorLogoCrop.uploading = false
  }
}

function buildSponsorLogoCropFile() {
  return new Promise((resolve, reject) => {
    const image = new Image()
    image.onload = () => {
      const canvas = document.createElement('canvas')
      canvas.width = sponsorLogoCropOutputWidth
      canvas.height = sponsorLogoCropOutputHeight
      const context = canvas.getContext('2d')
      if (!context) {
        reject(new Error('无法处理 Logo 图片'))
        return
      }
      context.fillStyle = '#ffffff'
      context.fillRect(0, 0, canvas.width, canvas.height)
      const { widthPercent, heightPercent } = sponsorLogoCropGeometry.value
      const drawWidth = canvas.width * (widthPercent / 100)
      const drawHeight = canvas.height * (heightPercent / 100)
      const drawX = (canvas.width - drawWidth) / 2 + canvas.width * (sponsorLogoCrop.x / 100)
      const drawY = (canvas.height - drawHeight) / 2 + canvas.height * (sponsorLogoCrop.y / 100)
      context.imageSmoothingQuality = 'high'
      context.drawImage(image, drawX, drawY, drawWidth, drawHeight)
      canvas.toBlob((blob) => {
        if (!blob) {
          reject(new Error('Logo 图片导出失败'))
          return
        }
        const sourceName = sponsorLogoCrop.file?.name || 'sponsor-logo.png'
        const filename = sourceName.replace(/\.[^.]+$/, '') || 'sponsor-logo'
        resolve(new File([blob], `${filename}-display.png`, { type: 'image/png' }))
      }, 'image/png')
    }
    image.onerror = () => reject(new Error('Logo 图片读取失败'))
    image.src = sponsorLogoCrop.previewUrl
  })
}

async function saveSponsors() {
  const invalid = sponsorForm.find((sponsor) => !sponsor.tierLabel || !sponsor.sponsorName)
  if (invalid) {
    ElMessage.warning('请补齐赞助等级和品牌名称')
    return
  }
  const sponsors = await updateCompetitionSponsors(competition.value.id, {
    items: sponsorForm.map((sponsor, index) => ({
      id: sponsor.id || null,
      tierLabel: sponsor.tierLabel,
      sponsorName: sponsor.sponsorName,
      logoAssetId: sponsor.logoAssetId || null,
      sortOrder: Number.isFinite(Number(sponsor.sortOrder)) ? Number(sponsor.sortOrder) : index,
      featured: Boolean(sponsor.featured),
      enabled: sponsor.enabled !== false,
    })),
  })
  competition.value = normalizeDetail({ ...competition.value, sponsors })
  resetForms()
  ElMessage.success('赞助商配置已保存')
}

async function syncCategoryFormFromStyleLibrary() {
  const groups = styleCategoryGroups.value
  if (!groups.length) {
    ElMessage.warning('当前风格库没有可用分类')
    return
  }
  if (categoryForm.length) {
    try {
      await ElMessageBox.confirm(
        `将按当前风格库的 ${groups.length} 个分类重建投递组别，并为每组预置该分类下的风格，保存前仍可调整。`,
        '按分类生成投递组别',
        { confirmButtonText: '生成', cancelButtonText: '取消', type: 'warning' },
      )
    } catch {
      return
    }
  }
  categoryForm.splice(0, categoryForm.length, ...groups.map((group) => (
    createCategoryItem(group.name, group.styles.map((style) => style.name))
  )))
  ElMessage.success('已按风格分类生成投递组别')
}

function categoryScopePayload(item) {
  if (!isCategoryRestricted(item)) return null
  return item.styleNames.filter((name) => allStyleNameSet.value.has(name))
}

async function saveEntryConfig() {
  const library = getStyleLibrary(selectedStyleLibraryVersion.value, styleLibraryOptions.value)
  const namedCategories = categoryForm.filter((item) => item.name.trim())
  const categoryItems = namedCategories.map((item, index) => ({
    name: item.name.trim(),
    sortOrder: index,
    styleNames: categoryScopePayload(item),
  }))
  const fieldItems = entryFieldForm
    .filter((field) => field.fieldLabel)
    .map((field, index) => ({
      fieldKey: field.fieldKey || createEntryFieldKey(),
      fieldLabel: field.fieldLabel,
      fieldType: field.fieldType,
      helpText: field.helpText,
      options: field.options || [],
      required: Boolean(field.required),
      visibleToJudges: Boolean(field.visibleToJudges),
      sortOrder: index,
    }))
  if (!categoryItems.length) {
    ElMessage.warning('请至少保留 1 个投递组别')
    return
  }
  if (!library?.value) {
    ElMessage.warning('请选择风格库')
    return
  }
  const invalidScope = namedCategories.find((item) => (
    isCategoryRestricted(item) && !categoryScopePayload(item).length
  ))
  if (invalidScope) {
    ElMessage.warning(`「${invalidScope.name}」至少选择 1 个风格，或改为不限风格`)
    invalidScope.expanded = true
    return
  }
  const unmatchedScope = namedCategories.find((item) => unmatchedStyleNames(item).length)
  if (unmatchedScope) {
    ElMessage.warning(`「${unmatchedScope.name}」有风格不在当前风格库，请先移除`)
    unmatchedScope.expanded = true
    return
  }
  let detail = competition.value
  if (editable.value.styleLibrary && selectedStyleLibraryVersion.value !== competition.value.styleLibraryVersion) {
    detail = await updateCompetitionStyles(competition.value.id, { styleLibraryVersion: library.value })
  }
  if (editable.value.categories) {
    detail = await updateCompetitionCategories(competition.value.id, { items: categoryItems })
  } else if (editable.value.styleLibrary) {
    detail = await updateCompetitionCategoryStyleScopes(competition.value.id, {
      items: competition.value.categories.map((category) => {
        const item = namedCategories.find((entry) => entry.name === category.name)
        return {
          categoryId: category.id,
          styleNames: item ? categoryScopePayload(item) : null,
        }
      }),
    })
  }
  if (editable.value.entryFields) {
    detail = await updateCompetitionEntryFields(competition.value.id, { items: fieldItems })
  }
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  ElMessage.success('报名配置已保存')
}

function validateScoreScope(categoryId) {
  const scopeLabel = scoreScopeLabel(categoryId)
  const configs = sortScoreConfigs(scoreConfigsForScope(categoryId))
  if (configs.length !== 3) return `${scopeLabel}缺少评审角色`
  for (const config of configs) {
    const roleLabel = `${scopeLabel} · ${roleLabels[config.role]}`
    if (Number(config.minCommentLength || 0) > 0
      && !config.dimensions.some((dimension) => dimension.noteEnabled !== false)) {
      return `${roleLabel}评语字数下限大于 0，但没有评语输入项`
    }
    if (!isFlexibleScoreRole(config.role)) {
      const dimension = config.dimensions[0]
      if (config.dimensions.length !== 1
        || !dimension?.scored
        || dimension?.checkbox
        || Number(dimension?.maxScore || 0) !== 50) {
        return `${roleLabel}需配置 1 个 50 分共识评分项`
      }
      continue
    }
    if (config.dimensions.length < FLEXIBLE_DIMENSION_MIN || config.dimensions.length > FLEXIBLE_DIMENSION_MAX) {
      return `${roleLabel}需配置 ${FLEXIBLE_DIMENSION_MIN}-${FLEXIBLE_DIMENSION_MAX} 个维度`
    }
    if (!config.dimensions.some((dimension) => dimension.scored)) {
      return `${roleLabel}至少需要 1 个评分项`
    }
    if (getScoreTotal(config) !== 50) return `${roleLabel}评分项合计需为 50`
    const labels = []
    for (const dimension of config.dimensions) {
      const label = String(dimension.label || '').trim()
      if (!label) return `${roleLabel}存在未命名的维度`
      labels.push(label)
      if (dimension.scored && Number(dimension.maxScore || 0) <= 0) {
        return `${roleLabel}「${label}」分值需大于 0`
      }
      if (dimension.checkbox) {
        const options = dimensionOptions(dimension)
        if (!options.length) return `${roleLabel}「${label}」至少配置 1 个选项`
        if (new Set(options).size !== options.length) return `${roleLabel}「${label}」存在重复选项`
      }
    }
    if (new Set(labels).size !== labels.length) return `${roleLabel}存在重名维度`
  }
  return ''
}

async function saveScoreConfigs() {
  for (const categoryId of scoreScopeCategoryIds.value) {
    const error = validateScoreScope(categoryId)
    if (error) {
      ElMessage.warning(error)
      return
    }
  }
  await updateScoreConfigs(competition.value.id, {
    configs: scoreConfigForm.map((config) => ({
      categoryId: Number(config.categoryId || 0),
      judgeRoleType: config.role,
      minCommentLength: Number(config.minCommentLength || 0),
      dimensions: config.dimensions.map((dimension) => {
        const scored = Boolean(dimension.scored)
        const checkbox = Boolean(dimension.checkbox)
        const base = {
          key: dimension.key,
          label: String(dimension.label || '').trim(),
          kind: checkbox ? 'CHECK' : (scored ? 'SCORE' : 'TEXT'),
          scored,
          checkbox,
          noteEnabled: checkbox ? Boolean(dimension.noteEnabled) : true,
          notePrompt: dimension.notePrompt,
        }
        if (scored) {
          base.maxScore = Number(dimension.maxScore || 0)
        }
        if (checkbox) {
          return {
            ...base,
            required: Boolean(dimension.required),
            selectionMode: normalizeSelectionMode(dimension.selectionMode),
            options: dimensionOptions(dimension),
          }
        }
        return { ...base, required: scored ? null : Boolean(dimension.required) }
      }),
    })),
  })
  await loadDetail()
  ElMessage.success('评分表已保存')
}

watch(selectedStyleLibraryVersion, (next, previous) => {
  if (!next || !previous || next === previous) return
  const previousLibrary = getStyleLibrary(previous, styleLibraryOptions.value)
  const nextLibrary = getStyleLibrary(next, styleLibraryOptions.value)
  if (!previousLibrary?.styleItems?.length || !nextLibrary?.styleItems?.length) return
  const codeByName = new Map(previousLibrary.styleItems.map((style) => [style.name, style.styleCode]))
  const nameByCode = new Map(nextLibrary.styleItems
    .filter((style) => style.styleCode)
    .map((style) => [style.styleCode, style.name]))
  categoryForm.forEach((item) => {
    if (!Array.isArray(item.styleNames)) return
    item.styleNames = [...new Set(item.styleNames.map((name) => (
      nameByCode.get(codeByName.get(name)) || name
    )))]
    if (item.expanded) ensureActiveCategory(item)
  })
})

async function saveStyleLibrary() {
  const library = getStyleLibrary(selectedStyleLibraryVersion.value, styleLibraryOptions.value)
  if (!library?.value) {
    ElMessage.warning('请选择风格库')
    return
  }
  const detail = await updateCompetitionStyles(competition.value.id, { styleLibraryVersion: library.value })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  ElMessage.success('报名风格库已保存')
}

async function saveEntryFields() {
  const fieldItems = entryFieldForm
    .filter((field) => field.fieldLabel)
    .map((field, index) => ({
      fieldKey: field.fieldKey || createEntryFieldKey(),
      fieldLabel: field.fieldLabel,
      fieldType: field.fieldType,
      helpText: field.helpText,
      options: ['select', 'multi_select'].includes(field.fieldType) ? (field.options || []).filter(Boolean) : [],
      required: Boolean(field.required),
      visibleToJudges: Boolean(field.visibleToJudges),
      sortOrder: index,
    }))
  const invalid = fieldItems.find((field) => ['select', 'multi_select'].includes(field.fieldType)
    && [...new Set(field.options)].length < 2)
  if (invalid) {
    ElMessage.warning(`“${invalid.fieldLabel}”至少需要 2 个不重复候选项`)
    return
  }
  const detail = await updateCompetitionEntryFields(competition.value.id, { items: fieldItems })
  competition.value = normalizeDetail(detail)
  resetForms()
  applyRoundState()
  ElMessage.success('报名补充信息已保存')
}

function isFlexibleScoreRole(role) {
  return role === 'CROSS' || role === 'PROFESSIONAL'
}

function scoreConfigsForScope(categoryId) {
  return scoreConfigForm.filter((config) => Number(config.categoryId || 0) === Number(categoryId || 0))
}

function sortScoreConfigs(configs) {
  return [...configs].sort((left, right) => (
    SCORE_ROLE_ORDER.indexOf(left.role) - SCORE_ROLE_ORDER.indexOf(right.role)
  ))
}

function scoreScopeLabel(categoryId) {
  if (!Number(categoryId)) return '通用评分表'
  const category = (competition.value?.categories || []).find((item) => Number(item.id) === Number(categoryId))
  return category?.name || `组别 ${categoryId}`
}

function buildScoreConfigCard(item) {
  const categoryId = Number(item.categoryId || 0)
  const role = item.judgeRoleType || item.role
  return {
    categoryId,
    role,
    minCommentLength: Number(item.minCommentLength ?? defaultMinCommentLength(role)),
    dimensions: (item.dimensions || []).map((dimension, index) => {
      const legacyKind = normalizeDimensionKind(dimension.kind)
      const scored = dimension.scored !== undefined && dimension.scored !== null
        ? Boolean(dimension.scored)
        : legacyKind !== 'TEXT' && legacyKind !== 'CHECK'
      const checkbox = dimension.checkbox !== undefined && dimension.checkbox !== null
        ? Boolean(dimension.checkbox)
        : legacyKind === 'CHECK'
      const options = checkbox
        ? (dimension.options || []).map((option) => String(option || '').trim()).filter(Boolean)
        : []
      return {
        key: dimension.key || `${role.toLowerCase()}_${index + 1}`,
        label: dimension.label || '',
        scored,
        checkbox,
        noteEnabled: checkbox
          ? (dimension.noteEnabled !== undefined && dimension.noteEnabled !== null ? Boolean(dimension.noteEnabled) : true)
          : true,
        lastNoteEnabled: checkbox
          ? (dimension.noteEnabled !== undefined && dimension.noteEnabled !== null ? Boolean(dimension.noteEnabled) : true)
          : true,
        maxScore: scored ? Number(dimension.maxScore || 0) : null,
        lastMaxScore: Number(dimension.maxScore || 10),
        selectionMode: checkbox ? normalizeSelectionMode(dimension.selectionMode) : 'MULTI',
        required: checkbox || !scored ? Boolean(dimension.required) : false,
        options,
        optionsText: options.join('\n'),
        optionsOpen: false,
        notePrompt: dimension.notePrompt || '',
        localId: `${categoryId}-${role}-${index}-${Date.now()}`,
      }
    }),
  }
}

function normalizeDimensionKind(kind) {
  const normalized = String(kind || 'SCORE').toUpperCase()
  return ['SCORE', 'TEXT', 'CHECK'].includes(normalized) ? normalized : 'SCORE'
}

function normalizeSelectionMode(mode) {
  return String(mode || '').toUpperCase() === 'SINGLE' ? 'SINGLE' : 'MULTI'
}

function dimensionOptions(dimension) {
  return String(dimension.optionsText || '')
    .split(/\r?\n|\t/)
    .map((option) => option.trim())
    .filter(Boolean)
}

function dimensionOptionCount(dimension) {
  return dimensionOptions(dimension).length
}

function toggleDimensionScored(dimension) {
  dimension.scored = !dimension.scored
  normalizeDimensionMode(dimension)
}

function toggleDimensionCheckbox(dimension) {
  dimension.checkbox = !dimension.checkbox
  normalizeDimensionMode(dimension)
}

function normalizeDimensionMode(dimension) {
  if (dimension.scored) {
    dimension.maxScore = Number(dimension.maxScore || dimension.lastMaxScore || 0) || 10
    dimension.lastMaxScore = Number(dimension.maxScore || 10)
  } else {
    dimension.lastMaxScore = Number(dimension.maxScore || dimension.lastMaxScore || 10)
    dimension.maxScore = null
  }
  if (dimension.checkbox) {
    dimension.noteEnabled = dimension.lastNoteEnabled !== false
    dimension.lastNoteEnabled = dimension.noteEnabled
    dimension.selectionMode = normalizeSelectionMode(dimension.selectionMode)
    dimension.optionsOpen = true
  } else {
    dimension.lastNoteEnabled = dimension.noteEnabled !== false
    dimension.noteEnabled = true
    dimension.optionsOpen = false
  }
  dimension.required = dimension.checkbox || !dimension.scored ? Boolean(dimension.required) : false
}

function addScoreScope() {
  const categoryId = Number(newScoreScopeCategoryId.value || 0)
  if (!categoryId || scoreConfigsForScope(categoryId).length) return
  const source = sortScoreConfigs(scoreConfigsForScope(0))
  const configs = source.length ? source : defaultScoreConfigs().map((item) => ({
    role: item.role,
    dimensions: item.dimensions,
  }))
  configs.forEach((config) => {
    scoreConfigForm.push(buildScoreConfigCard({
      categoryId,
      judgeRoleType: config.role,
      minCommentLength: config.minCommentLength,
      dimensions: config.dimensions,
    }))
  })
  selectedScoreScopeId.value = categoryId
  newScoreScopeCategoryId.value = null
}

async function removeScoreScope() {
  const categoryId = Number(selectedScoreScopeId.value || 0)
  if (!categoryId) return
  try {
    await ElMessageBox.confirm(`删除「${scoreScopeLabel(categoryId)}」的专属评分表后，该组别将使用通用评分表。`, '删除特殊评分表', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  const remaining = scoreConfigForm.filter((config) => Number(config.categoryId || 0) !== categoryId)
  scoreConfigForm.splice(0, scoreConfigForm.length, ...remaining)
  selectedScoreScopeId.value = 0
}

function addScoreDimension(config) {
  if (!isFlexibleScoreRole(config.role)) return
  if (config.dimensions.length >= FLEXIBLE_DIMENSION_MAX) {
    ElMessage.warning(`${roleLabels[config.role]}最多配置 ${FLEXIBLE_DIMENSION_MAX} 个维度`)
    return
  }
  const keyPrefix = config.role.toLowerCase()
  const existingKeys = new Set(config.dimensions.map((dimension) => dimension.key))
  let nextIndex = config.dimensions.length + 1
  while (existingKeys.has(`${keyPrefix}_${nextIndex}`)) nextIndex += 1
  config.dimensions.push({
    key: `${keyPrefix}_${nextIndex}`,
    label: '',
    scored: true,
    checkbox: false,
    noteEnabled: true,
    lastNoteEnabled: true,
    maxScore: 10,
    lastMaxScore: 10,
    selectionMode: 'MULTI',
    required: false,
    options: [],
    optionsText: '',
    optionsOpen: false,
    notePrompt: '',
    localId: `${config.categoryId}-${keyPrefix}-${Date.now()}-${nextIndex}`,
  })
}

function removeScoreDimension(config, index) {
  if (!isFlexibleScoreRole(config.role)) return
  if (config.dimensions.length <= FLEXIBLE_DIMENSION_MIN) {
    ElMessage.warning(`${roleLabels[config.role]}至少保留 ${FLEXIBLE_DIMENSION_MIN} 个维度`)
    return
  }
  config.dimensions.splice(index, 1)
}

function defaultMinCommentLength(role) {
  if (role === 'CROSS') return 50
  if (role === 'PROFESSIONAL') return 30
  return 0
}

async function handlePrimaryAction() {
  const action = stagePrimaryAction.value.action
  if (action === 'publishRegistration') {
    openPublishRegistrationConfirm()
    return
  }
  if (action === 'closeRegistration') {
    openCloseRegistrationConfirm()
    return
  }
  await handleStageAction(action)
}

function openPublishRegistrationConfirm() {
  if (!stagePrimaryAction.value.enabled || !competition.value) return
  publishRegistrationConfirmOpen.value = true
}

function closePublishRegistrationConfirm() {
  if (publishRegistrationLoading.value) return
  publishRegistrationConfirmOpen.value = false
}

async function confirmPublishRegistration() {
  if (!competition.value || publishRegistrationLoading.value) return
  publishRegistrationLoading.value = true
  try {
    const detail = await openCompetitionRegistration(competition.value.id)
    competition.value = normalizeDetail(detail)
    resetForms()
    applyRoundState()
    publishRegistrationConfirmOpen.value = false
    ElMessage.success('报名已发布')
  } finally {
    publishRegistrationLoading.value = false
  }
}

function openCloseRegistrationConfirm() {
  if (!stagePrimaryAction.value.enabled || !competition.value) return
  closeRegistrationConfirmOpen.value = true
}

function closeRegistrationConfirm() {
  if (closeRegistrationLoading.value) return
  closeRegistrationConfirmOpen.value = false
}

async function confirmCloseRegistration() {
  if (!competition.value || closeRegistrationLoading.value) return
  closeRegistrationLoading.value = true
  try {
    const detail = await closeCompetitionRegistration(competition.value.id)
    competition.value = normalizeDetail(detail)
    resetForms()
    applyRoundState()
    closeRegistrationConfirmOpen.value = false
    ElMessage.success('报名已截止')
  } finally {
    closeRegistrationLoading.value = false
  }
}

async function handleDeleteCompetition() {
  if (!competition.value) return
  const draft = competition.value.status === 'DRAFT'
  const title = draft ? '删除/归档草稿比赛' : '归档比赛'
  const confirmText = draft ? '删除/归档草稿' : '归档比赛'
  const message = draft
    ? `如果「${competition.value.name}」尚未产生报名或轮次数据，将从管理台账中删除；如果已有业务数据，将改为归档并保留记录`
    : `归档后，「${competition.value.name}」将退出厂牌端和常用管理列表，报名、评分、轮次与结果记录会保留用于追溯`
  openBusinessConfirm({
    action: 'deleteCompetition',
    kicker: draft ? '草稿处理' : '比赛归档',
    title,
    copy: message,
    summary: competitionSummaryItems([
      { label: '报名酒款', value: `${competition.value.entriesSummary?.total ?? competition.value.entries?.length ?? 0} 款` },
      { label: '轮次', value: `${rounds.value.length} 轮` },
    ]),
    confirmText,
    loadingText: draft ? '处理中' : '归档中',
  })
}

async function runDeleteCompetition() {
  const draft = competition.value.status === 'DRAFT'
  await deleteCompetition(competition.value.id)
  ElMessage.success(draft ? '草稿比赛已处理' : '比赛已归档')
  router.replace('/admin/competitions')
}

async function handleStageAction(action) {
  if (action === 'publishRegistration') {
    openPublishRegistrationConfirm()
    return
  }
  if (action === 'closeRegistration') {
    openCloseRegistrationConfirm()
    return
  }
  if (action === 'prepareJudging') {
    prepareJudgingAction()
    return
  }
  if (action === 'goToRoundAllocation') {
    goToRoundAllocation()
    return
  }
  if (action === 'createFirstRound') {
    activeTab.value = 'judges'
    goToRoundAllocation()
    return
  }
  if (action === 'publishCurrentRound') {
    publishCurrentRound()
    return
  }
  if (action === 'lockCurrentRound') {
    lockCurrentRound()
    return
  }
  if (action === 'lockSourceRound') {
    lockCurrentDraftSourceRound()
    return
  }
  if (action === 'createNextRound') {
    activeTab.value = 'rounds'
    openCreateRoundDialog()
    return
  }
  if (action === 'goToResults') {
    goToResults()
    return
  }
  if (action === 'openLiveDashboard') {
    openLiveDashboard()
  }
}

function showPendingStageMessage(actionName) {
  ElMessage.info(`${actionName}暂未开放`)
}

function openLiveDashboard() {
  router.push({
    path: '/admin/live-board',
    query: competition.value?.id ? { competitionId: competition.value.id } : {},
  })
}

function openSelectedStyleLibrary() {
  const libraryValue = selectedStyleLibrary.value?.value || selectedStyleLibraryVersion.value || competition.value?.styleLibraryVersion
  router.push({
    path: '/admin/style-libraries',
    query: libraryValue ? { library: libraryValue } : {},
  })
}

function setupStyleDistributionObserver() {
  updateStyleDistributionOverflow()
  if (typeof ResizeObserver === 'undefined' || !styleDistributionListRef.value) return
  styleDistributionResizeObserver = new ResizeObserver(updateStyleDistributionOverflow)
  styleDistributionResizeObserver.observe(styleDistributionListRef.value)
}

function updateStyleDistributionOverflow() {
  const element = styleDistributionListRef.value
  if (!element || activeTab.value !== 'entryConfig') {
    styleDistributionHasOverflow.value = false
    return
  }
  styleDistributionHasOverflow.value = element.scrollHeight > element.clientHeight + 1
}

function goToResults() {
  activeTab.value = 'results'
}

function focusRoundProgress() {
  activeTab.value = 'rounds'
  requestAnimationFrame(() => {
    roundProgressSection.value?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  })
}
</script>

<style scoped src="./competitionFeeControls.css"></style>
<style scoped src="./CompetitionDetail.css"></style>
