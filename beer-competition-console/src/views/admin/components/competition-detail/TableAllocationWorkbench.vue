<template>
  <section
    :class="['allocation-workbench', { 'overview-workbench': allocationMode === 'overview', saving }]"
    :aria-busy="saving"
    :inert="saving"
  >
    <span v-if="saving" class="allocation-save-state">保存中</span>
    <section v-if="allocationMode === 'judges'" class="allocation-grid">
      <template v-if="usesRoundJudgeEditor">
      <aside class="resource-panel judge-resource-panel">
        <label class="search-box">
          <Search />
          <input v-model="judgeKeywordModel" placeholder="搜索姓名、手机号、资质、回避" />
        </label>
        <div class="resource-list">
          <article
            v-for="judge in filteredJudgePool"
            :key="judge.publicId"
            :class="['resource-card', { assigned: isRoundJudgeAssigned(judge.publicId), disabled: !isJudgeActive(judge) }]"
            :draggable="canEditRoundJudges && isJudgeActive(judge) && !isRoundJudgeAssigned(judge.publicId)"
            @dragstart="$emit('startJudgeDrag', judge)"
            @dragend="$emit('clearDrag')"
          >
            <span class="avatar">{{ getJudgeInitial(judge.name) }}</span>
            <div class="resource-body">
              <strong>{{ judge.name || '未填写姓名' }}</strong>
              <p class="judge-meta" :title="judgeMetaFull(judge, formatJudgeQualification(judge.qualification))">
                <span class="judge-meta-main">{{ formatJudgeQualification(judge.qualification) }}</span>
                <span v-if="hasJudgeBreweryConflict(judge)" class="judge-meta-conflict">
                  <span v-if="judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification))" class="judge-meta-brewery">{{ judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification)) }}</span>
                  <span class="judge-meta-flag">需回避</span>
                </span>
              </p>
            </div>
            <div class="resource-card-actions">
              <span
                v-if="isRoundJudgeAssigned(judge.publicId)"
                class="assign-chip"
                :title="getRoundJudgeAssignmentDetail(judge.publicId)"
              >
                {{ getRoundJudgeAssignmentPosition(judge.publicId) }}
              </span>
              <button
                v-else
                type="button"
                :disabled="!canAddRoundJudge(judge)"
                @click="addJudgeToRankingTarget(judge)"
              >
                {{ getRoundJudgeActionLabel(judge) }}
              </button>
            </div>
          </article>
          <template v-if="disabledJudgePool.length">
            <button class="pool-group-toggle" type="button" @click="disabledPoolExpanded = !disabledPoolExpanded">
              <span>已停用评审</span>
              <b>{{ disabledJudgePool.length }}</b>
              <em>{{ disabledPoolExpanded ? '收起' : '展开' }}</em>
            </button>
            <article
              v-for="judge in disabledPoolExpanded ? disabledJudgePool : []"
              :key="`disabled-round-${judge.publicId}`"
              class="resource-card disabled"
            >
              <span class="avatar">{{ getJudgeInitial(judge.name) }}</span>
              <div class="resource-body">
                <strong>{{ judge.name || '未填写姓名' }}</strong>
                <p class="judge-meta" :title="judgeMetaFull(judge, formatJudgeQualification(judge.qualification))">
                  <span class="judge-meta-main">{{ formatJudgeQualification(judge.qualification) }}</span>
                  <span v-if="hasJudgeBreweryConflict(judge)" class="judge-meta-conflict">
                    <span v-if="judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification))" class="judge-meta-brewery">{{ judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification)) }}</span>
                    <span class="judge-meta-flag">需回避</span>
                  </span>
                </p>
                <em class="assignment-status">已停用，不能加入</em>
              </div>
            </article>
          </template>
        </div>
      </aside>

      <main class="table-board judge-board">
        <article
          v-for="table in currentRoundTables"
          :key="table.id"
          :class="['desk-card', { active: selectedRoundTableId === table.id, danger: getRoundTableIssues(table).length || getRoundTableAdvisories(table).length }]"
          @click="selectRankingTable(table.id)"
        >
          <header class="desk-summary">
            <div class="desk-summary-main">
              <input
                v-if="isRoundTableNameEditable(table)"
                class="round-table-name-input"
                :value="table.name"
                aria-label="评审桌名称"
                @input="updateRoundTableName(table, $event.target.value)"
                @blur="commitRoundTableName(table, $event.target.value)"
                @keydown.enter.prevent="$event.target.blur()"
              />
              <h3 v-else>{{ table.name }}</h3>
            </div>
            <div class="desk-summary-side">
              <em :class="['desk-status', getRoundTableIssues(table).length ? 'warning' : 'ok']">
                {{ getRoundTableIssues(table)[0] || '分桌完整' }}
              </em>
              <button
                v-if="currentRound?.status === 'DRAFT'"
                class="icon-action desk-delete-action"
                type="button"
                title="删除桌"
                @click.stop="$emit('removeRoundTable', table.id)"
              >
                <Delete />
              </button>
            </div>
          </header>
          <p v-for="warning in getRoundTableAdvisories(table)" :key="warning" class="desk-warning-line">
            <Warning />
            <span>{{ warning }}</span>
          </p>
          <section :class="['role-grid', 'ranking-role-grid', { 'score-role-grid': currentRound?.type === 'SCORE' }]">
            <div
              :class="['role-lane', { active: isSelectedRankingRole(table.id, 'CAPTAIN') }]"
              @click.stop="selectRankingRole(table.id, 'CAPTAIN')"
              @dragover.prevent
              @drop.prevent="dropRankingJudge(table.id, 'CAPTAIN')"
            >
              <header>
                <strong>桌长</strong>
                <span>{{ table.captainPublicId ? 1 : 0 }} 人</span>
              </header>
              <article
                v-if="table.captainPublicId"
                :class="['mini-card', { 'replace-target': isJudgeDragActive && table.captainPublicId !== draggingJudgePublicId }]"
                @dragover.prevent
                @drop.prevent.stop="$emit('dropOnRoundMember', table.id, table.captainPublicId, 'CAPTAIN')"
              >
                <span class="avatar small">{{ getJudgeInitial(getJudge(table.captainPublicId)?.name) }}</span>
                <div>
                  <strong>{{ getJudge(table.captainPublicId)?.name || '未知评审' }}</strong>
                  <p class="judge-meta" :title="getJudgeMetaFull(table.captainPublicId, '桌长')">
                    <span class="judge-meta-main">桌长</span>
                    <span v-if="hasJudgeConflict(table.captainPublicId)" class="judge-meta-conflict">
                      <span v-if="getJudgeConflictBrewery(table.captainPublicId, '桌长')" class="judge-meta-brewery">{{ getJudgeConflictBrewery(table.captainPublicId, '桌长') }}</span>
                      <span class="judge-meta-flag">需回避</span>
                    </span>
                  </p>
                </div>
                <button v-if="canEditRoundJudges" class="icon-action" type="button" :title="isLiveRoundJudgeChange ? '标记离场' : '移除桌长'" @click.stop="$emit('updateTableCaptain', table.id, '')">
                  <Delete />
                </button>
              </article>
              <p v-else class="role-empty">
                从左侧拖入，或选中这里后点击“加入”
              </p>
            </div>
            <div
              v-if="currentRound?.type === 'SCORE'"
              v-for="role in scoreRoundMemberRoles"
              :key="role.value"
              :class="['role-lane', { active: isSelectedRankingRole(table.id, role.value) }]"
              @click.stop="selectRankingRole(table.id, role.value)"
              @dragover.prevent
              @drop.prevent="dropRankingJudge(table.id, role.value)"
            >
              <header>
                <strong>{{ role.label }}</strong>
                <span>{{ getScoreRoleMembers(table, role.value).length }} 人</span>
              </header>
              <article
                v-for="member in getScoreRoleMembers(table, role.value)"
                :key="member.judgePublicId"
                :class="['mini-card', { 'replace-target': isJudgeDragActive && member.judgePublicId !== draggingJudgePublicId }]"
                @dragover.prevent
                @drop.prevent.stop="$emit('dropOnRoundMember', table.id, member.judgePublicId, role.value)"
              >
                <span class="avatar small">{{ getJudgeInitial(member.name) }}</span>
                <div>
                  <strong>{{ member.name || getJudge(member.judgePublicId)?.name || '未知评审' }}</strong>
                  <p class="judge-meta" :title="getJudgeMetaFull(member.judgePublicId, member.roleLabel || formatRoundMemberRole(member.role))">
                    <span class="judge-meta-main">{{ member.roleLabel || formatRoundMemberRole(member.role) }}</span>
                    <span v-if="hasJudgeConflict(member.judgePublicId)" class="judge-meta-conflict">
                      <span v-if="getJudgeConflictBrewery(member.judgePublicId, member.roleLabel || formatRoundMemberRole(member.role))" class="judge-meta-brewery">{{ getJudgeConflictBrewery(member.judgePublicId, member.roleLabel || formatRoundMemberRole(member.role)) }}</span>
                      <span class="judge-meta-flag">需回避</span>
                    </span>
                  </p>
                </div>
                <button v-if="canEditRoundJudges" class="icon-action" type="button" :title="isLiveRoundJudgeChange ? '标记离场' : '移除评审'" @click.stop="$emit('removeRoundParticipant', table.id, member.judgePublicId)">
                  <Delete />
                </button>
              </article>
              <p v-if="getScoreRoleMembers(table, role.value).length === 0" class="role-empty">
                从左侧拖入，或选中这里后点击“加入”
              </p>
            </div>
            <div
              v-else
              :class="['role-lane', 'participant-lane', { active: isSelectedRankingRole(table.id, 'PARTICIPANT') }]"
              @click.stop="selectRankingRole(table.id, 'PARTICIPANT')"
              @dragover.prevent
              @drop.prevent="dropRankingJudge(table.id, 'PARTICIPANT')"
            >
              <header>
                <strong>参与评审</strong>
                <span>{{ getRankingParticipants(table).length }} 人</span>
              </header>
              <article
                v-for="member in getRankingParticipants(table)"
                :key="member.judgePublicId"
                :class="['mini-card', { 'replace-target': isJudgeDragActive && member.judgePublicId !== draggingJudgePublicId }]"
                @dragover.prevent
                @drop.prevent.stop="$emit('dropOnRoundMember', table.id, member.judgePublicId, 'PARTICIPANT')"
              >
                <span class="avatar small">{{ getJudgeInitial(member.name) }}</span>
                <div>
                  <strong>{{ member.name || getJudge(member.judgePublicId)?.name || '未知评审' }}</strong>
                  <p class="judge-meta" :title="getJudgeMetaFull(member.judgePublicId, '参与评审')">
                    <span class="judge-meta-main">参与评审</span>
                    <span v-if="hasJudgeConflict(member.judgePublicId)" class="judge-meta-conflict">
                      <span v-if="getJudgeConflictBrewery(member.judgePublicId, member.roleLabel || formatRoundMemberRole(member.role))" class="judge-meta-brewery">{{ getJudgeConflictBrewery(member.judgePublicId, member.roleLabel || formatRoundMemberRole(member.role)) }}</span>
                      <span class="judge-meta-flag">需回避</span>
                    </span>
                  </p>
                </div>
                <button v-if="canEditRoundJudges" class="icon-action" type="button" :title="isLiveRoundJudgeChange ? '标记离场' : '移除评审'" @click.stop="$emit('removeRoundParticipant', table.id, member.judgePublicId)">
                  <Delete />
                </button>
              </article>
              <p v-if="getRankingParticipants(table).length === 0" class="role-empty">
                默认加入到这里，也可以拖入
              </p>
            </div>
          </section>
          <section v-if="getRemovedRoundMembers(table).length" class="removed-member-strip">
            <strong>离场记录</strong>
            <span v-for="member in getRemovedRoundMembers(table)" :key="`removed-${member.judgePublicId}`">
              {{ member.name || getJudge(member.judgePublicId)?.name || '未知评审' }} · {{ member.removedTime ? formatPresenceTime(member.removedTime) : '已离场' }}
            </span>
          </section>
        </article>
      </main>

      <aside class="control-panel check-panel">
        <section class="control-section">
          <strong>当前轮次</strong>
          <div class="round-switch" aria-label="当前轮次">
            <button
              v-for="round in displayRounds"
              :key="round.id"
              :class="{ active: round.id === activeRoundId }"
              type="button"
              @click="$emit('selectRound', round.id)"
            >
              {{ round.name }}
            </button>
          </div>
        </section>
        <section class="control-section">
          <strong>分配对象</strong>
          <div class="mode-switch" aria-label="编辑对象">
            <button :class="{ active: allocationMode === 'judges' }" type="button" @click="$emit('update:allocationMode', 'judges')">评审</button>
            <button :class="{ active: allocationMode === 'entries' }" type="button" @click="$emit('update:allocationMode', 'entries')">酒款</button>
            <button :class="{ active: allocationMode === 'overview' }" type="button" @click="$emit('update:allocationMode', 'overview')">总览</button>
          </div>
        </section>
        <section v-if="currentRound?.type === 'RANKING'" class="control-section">
          <strong class="control-title">
            轮次目标
            <span class="help-hint" tabindex="0" role="img" aria-label="查看说明" :data-tooltip="currentRoundTargetHint">i</span>
          </strong>
          <label class="stack-field target-mode-field">
            <select
              :value="currentRoundTargetMode"
              :disabled="currentRound?.status !== 'DRAFT'"
              @change="$emit('updateRoundTargetMode', $event.target.value)"
            >
              <option v-for="option in roundTargetOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </option>
            </select>
          </label>
        </section>
        <section class="control-section">
          <strong>操作</strong>
          <button v-if="currentRound?.status === 'DRAFT'" class="add-desk" type="button" @click="$emit('addRoundTable')">
            新增桌
          </button>
          <button
            :class="['main-action', { blocked: !canRunPrimaryRoundAction }]"
            type="button"
            :aria-disabled="!canRunPrimaryRoundAction"
            @click="$emit('publishCurrentRound')"
          >
            {{ primaryRoundActionLabel }}
          </button>
        </section>
        <section class="control-section">
          <strong>{{ currentRound?.name }}检查</strong>
          <p v-for="issue in roundValidationIssues" :key="issue" class="warning">
            <Warning />
            <span>{{ issue }}</span>
          </p>
          <p v-if="currentRoundAdvisories.length" class="advisory-label">风险提示</p>
          <p v-for="warning in currentRoundAdvisories" :key="warning" class="advisory">
            <Warning />
            <span>{{ warning }}</span>
          </p>
          <p v-if="roundValidationIssues.length === 0 && publishDisabledReason" class="warning">
            <Warning />
            <span>{{ publishDisabledReason }}</span>
          </p>
          <p v-if="roundValidationIssues.length === 0 && !publishDisabledReason" class="ok">
            <CircleCheck />
            <span>{{ currentRound?.type === 'SCORE' ? '首轮可以发布' : '排序轮可以发布' }}</span>
          </p>
        </section>
      </aside>
      </template>

      <template v-else>
      <aside class="resource-panel judge-resource-panel">
        <label class="search-box">
          <Search />
          <input v-model="judgeKeywordModel" placeholder="搜索姓名、手机号、资质、回避" />
        </label>
        <div class="filter-row primary-filter-row">
          <button
            v-for="filter in roleFilters"
            :key="filter.value"
            :class="{ active: judgeRoleFilter === filter.value }"
            type="button"
            @click="$emit('update:judgeRoleFilter', filter.value)"
          >
            <span>{{ filter.label }}</span>
            <b>{{ judgeFilterCounts[filter.value] || 0 }}</b>
          </button>
        </div>
        <div class="resource-list">
          <article
            v-for="judge in filteredJudgePool"
            :key="judge.publicId"
            :class="['resource-card', { assigned: isAssigned(judge.publicId), disabled: !isJudgeActive(judge) }]"
            :draggable="editableJudges && isJudgeActive(judge)"
            @dragstart="$emit('startJudgeDrag', judge)"
            @dragend="$emit('clearDrag')"
          >
            <span class="avatar">{{ getJudgeInitial(judge.name) }}</span>
            <div class="resource-body">
              <strong>{{ judge.name || '未填写姓名' }}</strong>
              <p class="judge-meta" :title="judgeMetaFull(judge, formatJudgeQualification(judge.qualification))">
                <span class="judge-meta-main">{{ formatJudgeQualification(judge.qualification) }}</span>
                <span v-if="hasJudgeBreweryConflict(judge)" class="judge-meta-conflict">
                  <span v-if="judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification))" class="judge-meta-brewery">{{ judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification)) }}</span>
                  <span class="judge-meta-flag">需回避</span>
                </span>
              </p>
              <em v-if="getJudgeAssignmentSummary(judge.publicId)" class="assignment-status">{{ getJudgeAssignmentSummary(judge.publicId) }}</em>
            </div>
            <button type="button" :disabled="!editableJudges || !isJudgeActive(judge)" @click="$emit('addJudgeToTarget', judge)">
              {{ isAssigned(judge.publicId) ? '调整到当前' : '加入' }}
            </button>
          </article>
          <template v-if="disabledJudgePool.length">
            <button class="pool-group-toggle" type="button" @click="disabledPoolExpanded = !disabledPoolExpanded">
              <span>已停用评审</span>
              <b>{{ disabledJudgePool.length }}</b>
              <em>{{ disabledPoolExpanded ? '收起' : '展开' }}</em>
            </button>
            <article
              v-for="judge in disabledPoolExpanded ? disabledJudgePool : []"
              :key="`disabled-base-${judge.publicId}`"
              class="resource-card disabled"
            >
              <span class="avatar">{{ getJudgeInitial(judge.name) }}</span>
              <div class="resource-body">
                <strong>{{ judge.name || '未填写姓名' }}</strong>
                <p class="judge-meta" :title="judgeMetaFull(judge, formatJudgeQualification(judge.qualification))">
                  <span class="judge-meta-main">{{ formatJudgeQualification(judge.qualification) }}</span>
                  <span v-if="hasJudgeBreweryConflict(judge)" class="judge-meta-conflict">
                    <span v-if="judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification))" class="judge-meta-brewery">{{ judgeConflictBrewery(judge, formatJudgeQualification(judge.qualification)) }}</span>
                    <span class="judge-meta-flag">需回避</span>
                  </span>
                </p>
                <em class="assignment-status">已停用，不能加入</em>
              </div>
            </article>
          </template>
        </div>
      </aside>

      <main class="table-board judge-board">
        <article
          v-for="(table, index) in judgeTableForm"
          :key="table.localId"
          :class="['desk-card', { active: selectedTableLocalId === table.localId, danger: tableValidationIssues(table).length || getBaseTableAdvisories(table).length }]"
        >
          <header class="desk-summary">
            <div class="desk-summary-main">
              <label v-if="editableJudges" class="desk-name-field">
                <span>桌号：</span>
                <input
                  :value="table.tableName"
                  placeholder="例如 A桌"
                  @input="$emit('updateJudgeTableName', table.localId, $event.target.value)"
                  @blur="$emit('updateJudgeTableName', table.localId, $event.target.value, { commit: true })"
                />
              </label>
              <h3 v-else>{{ table.tableName }}</h3>
            </div>
            <div class="desk-summary-side">
              <em :class="['desk-status', tableValidationIssues(table).length ? 'warning' : 'ok']">
                {{ tableValidationIssues(table)[0] || '人员完整' }}
              </em>
              <button v-if="editableJudges" class="icon-action desk-delete-action" type="button" @click="$emit('removeJudgeTable', index)">
                <Delete />
              </button>
            </div>
          </header>
          <p v-for="warning in getBaseTableAdvisories(table)" :key="warning" class="desk-warning-line">
            <Warning />
            <span>{{ warning }}</span>
          </p>
          <section class="role-grid">
            <div
              v-for="role in roleOptions"
              :key="role.value"
              :class="['role-lane', { active: selectedTableLocalId === table.localId && selectedRole === role.value }]"
              @click="$emit('selectAssignmentTarget', table, role.value)"
              @dragover.prevent
              @drop.prevent="$emit('dropOnRole', table, role.value)"
            >
              <header>
                <strong>{{ role.label }}</strong>
                <span>{{ assignmentsForTable(table, role.value).length }} 人</span>
              </header>
              <article
                v-for="assignment in assignmentsForTable(table, role.value)"
                :key="assignment.localId"
                class="mini-card"
                :draggable="editableJudges"
                @dragstart="$emit('startAssignmentDrag', assignment)"
                @dragend="$emit('clearDrag')"
              >
                <span class="avatar small">{{ getJudgeInitial(getJudge(assignment.judgePublicId)?.name) }}</span>
                <div>
                  <strong>{{ getJudge(assignment.judgePublicId)?.name || '未知评审' }}</strong>
                  <p v-if="hasJudgeConflict(assignment.judgePublicId)" class="judge-meta" :title="getJudgeMetaFull(assignment.judgePublicId, '')">
                    <span v-if="hasJudgeConflict(assignment.judgePublicId)" class="judge-meta-conflict">
                      <span v-if="getJudgeConflictBrewery(assignment.judgePublicId, '')" class="judge-meta-brewery">{{ getJudgeConflictBrewery(assignment.judgePublicId, '') }}</span>
                      <span class="judge-meta-flag">需回避</span>
                    </span>
                  </p>
                </div>
                <button v-if="editableJudges" class="icon-action" type="button" @click.stop="$emit('removeAssignment', assignment)">
                  <Delete />
                </button>
              </article>
              <p v-if="assignmentsForTable(table, role.value).length === 0" class="role-empty">
                点击或拖拽到这里分配{{ role.label }}
              </p>
            </div>
          </section>
        </article>
      </main>

      <aside class="control-panel check-panel">
        <section class="control-section">
          <strong>当前轮次</strong>
          <div class="round-switch" aria-label="当前轮次">
            <button
              v-for="round in displayRounds"
              :key="round.id"
              :class="{ active: round.id === activeRoundId }"
              type="button"
              @click="$emit('selectRound', round.id)"
            >
              {{ round.name }}
            </button>
          </div>
        </section>
        <section class="control-section">
          <strong>分配对象</strong>
          <div class="mode-switch" aria-label="编辑对象">
            <button :class="{ active: allocationMode === 'judges' }" type="button" @click="$emit('update:allocationMode', 'judges')">评审</button>
            <button :class="{ active: allocationMode === 'entries' }" type="button" @click="$emit('update:allocationMode', 'entries')">酒款</button>
            <button :class="{ active: allocationMode === 'overview' }" type="button" @click="$emit('update:allocationMode', 'overview')">总览</button>
          </div>
        </section>
        <section class="control-section">
          <strong>操作</strong>
          <button v-if="editableJudges" class="add-desk" type="button" @click="$emit('addJudgeTable')">新增基础桌</button>
          <button v-if="editableJudges" type="button" @click="$emit('saveJudgeDraft')">保存评审人员</button>
        </section>
        <section class="control-section">
        <strong>人员检查</strong>
        <p v-for="issue in validationIssues" :key="issue" class="warning">
          <Warning />
          <span>{{ issue }}</span>
        </p>
        <p v-if="baseTableAdvisories.length" class="advisory-label">风险提示（不影响保存）</p>
        <p v-for="warning in baseTableAdvisories" :key="warning" class="advisory">
          <Warning />
          <span>{{ warning }}</span>
        </p>
        <p v-if="validationIssues.length === 0 && !firstRoundExists" class="ok">
          <CircleCheck />
          <span>可以继续分配首轮酒款</span>
        </p>
        <p v-if="validationIssues.length === 0 && firstRoundExists" class="ok">
          <CircleCheck />
          <span>可以继续调整首轮草稿</span>
        </p>
        </section>
      </aside>
      </template>
    </section>

    <section v-else-if="allocationMode === 'entries'" class="allocation-grid entry-allocation-grid">
      <aside class="resource-panel">
        <div class="entry-search-row">
          <label class="search-box">
            <Search />
            <input v-model="roundKeywordModel" placeholder="搜索酒名、编号、短编号、风格" />
          </label>
          <button
            v-if="currentRound?.status === 'DRAFT'"
            class="entry-add-selected"
            type="button"
            :disabled="!selectedEntryUuids.length"
            @click="$emit('addSelectedToTable')"
          >
            加入
          </button>
        </div>
        <div class="filter-row">
          <button
            v-for="category in roundCategoryFilters"
            :key="category"
            :class="{ active: roundCategoryFilter === category }"
            type="button"
            @click="$emit('update:roundCategoryFilter', category)"
          >
            {{ category }}
          </button>
        </div>
        <div class="resource-list">
          <article
            v-for="entry in filteredRoundPool"
            :key="entry.uuid"
            :class="['resource-card entry', { assigned: getRoundEntryAssignment(entry.uuid), selected: selectedEntryUuids.includes(entry.uuid) }]"
            :draggable="currentRound?.status === 'DRAFT' && !getRoundEntryAssignment(entry.uuid)"
            @dragstart="$emit('startEntryDrag', entry.uuid)"
            @dragend="$emit('clearDrag')"
          >
            <input
              v-if="currentRound?.status === 'DRAFT'"
              type="checkbox"
              :checked="selectedEntryUuids.includes(entry.uuid)"
              :disabled="Boolean(getRoundEntryAssignment(entry.uuid))"
              @change="$emit('toggleEntrySelection', entry.uuid)"
            />
            <span v-else class="entry-select-placeholder" aria-hidden="true"></span>
            <div>
              <strong>{{ formatEntryName(entry) }}</strong>
              <small class="entry-meta-line" :title="formatEntryMeta(entry)">{{ formatEntryMeta(entry) }}</small>
            </div>
            <button
              v-if="!getRoundEntryAssignment(entry.uuid)"
              class="entry-add-action"
              type="button"
              :disabled="!selectedRoundTableId"
              @click="$emit('addEntryToSelectedTable', entry.uuid)"
            >
              加入
            </button>
            <span
              v-else
              class="assign-chip"
              :title="getRoundEntryStatusLabel(entry.uuid)"
            >
              {{ getRoundEntryAssignment(entry.uuid) }}
            </span>
          </article>
          <p v-if="!filteredRoundPool.length" class="resource-empty">暂无可分配酒款</p>
        </div>
      </aside>

      <main class="table-board">
        <article
          v-for="table in currentRoundTables"
          :key="table.id"
          :class="['desk-card', { active: selectedRoundTableId === table.id, danger: getRoundTableIssues(table).length || getRoundTableAdvisories(table).length }]"
          @click="$emit('selectRoundTable', table.id)"
          @dragover.prevent
          @drop.prevent="$emit('dropEntryOnRoundTable', table.id)"
        >
          <header class="entry-desk-header">
            <div class="entry-desk-title">
              <input
                v-if="isRoundTableNameEditable(table)"
                class="round-table-name-input"
                :value="table.name"
                aria-label="评审桌名称"
                @input="updateRoundTableName(table, $event.target.value)"
                @blur="commitRoundTableName(table, $event.target.value)"
                @keydown.enter.prevent="$event.target.blur()"
              />
              <h3 v-else>{{ table.name }}</h3>
              <span>{{ table.entryUuids.length }} 款</span>
              <span>桌长 {{ getJudge(table.captainPublicId)?.name || '未指定' }}</span>
            </div>
            <div class="desk-header-actions">
              <button
                v-if="currentRound?.status === 'DRAFT'"
                class="icon-action desk-delete-action"
                type="button"
                title="删除桌"
                @click.stop="$emit('removeRoundTable', table.id)"
              >
                <Delete />
              </button>
              <button
                v-if="currentRound?.status === 'DRAFT'"
                class="desk-auto-action"
                type="button"
                @click.stop="$emit('openEntryAutoAssign', table.id)"
              >
                快速分配
              </button>
            </div>
          </header>
          <p
            v-for="warning in getRoundTableAdvisories(table)"
            :key="warning"
            class="desk-warning-line"
          >
            <Warning />
            <span>{{ warning }}</span>
          </p>
          <div :class="['desk-config-row', { 'ranking-config-row': currentRound?.type === 'RANKING' }]">
            <label v-if="currentRound?.type === 'SCORE'" class="inline-scope compact-scope" @click.stop>
              <span>范围</span>
              <select
                :value="getTableScopeValue(table)"
                :disabled="currentRound?.status !== 'DRAFT'"
                @change="$emit('updateTableScope', table.id, $event.target.value)"
              >
                <option v-for="option in tableScopeOptions" :key="option.value" :value="option.value">
                  {{ option.label }}
                </option>
              </select>
            </label>
            <div v-if="showGroupAdvanceTargets(table)" class="category-target-total">
              <span>晋级合计</span>
              <strong>{{ table.categoryAdvanceTargets?.length ? table.targetCount + ' 款' : '—' }}</strong>
            </div>
            <label v-else-if="!isFeedbackOnlyScoreRound" class="inline-target compact-target" @click.stop>
              <span class="target-label">
                <span>{{ getTargetCountLabel(table) }}</span>
                <select
                  v-if="currentRound?.type === 'RANKING'"
                  class="target-scope-select"
                  :value="getTableScopeValue(table)"
                  :disabled="currentRound?.status !== 'DRAFT'"
                  aria-label="范围"
                  @change="$emit('updateTableScope', table.id, $event.target.value)"
                >
                  <option v-for="option in tableScopeOptions" :key="option.value" :value="option.value">
                    {{ option.label }}
                  </option>
                </select>
              </span>
              <input
                :value="table.targetCount || ''"
                aria-label="晋级数量"
                min="1"
                type="number"
                :disabled="currentRound?.status !== 'DRAFT' || isTargetCountFixed(table)"
                @input="$emit('updateTableTarget', table.id, Number($event.target.value || 1))"
              />
            </label>
          </div>
          <div v-if="showGroupAdvanceTargets(table)" class="category-targets" @click.stop>
            <label v-for="group in getScoreTableGroups(table)" :key="group.categoryId ?? 'unassigned'" class="category-target-row">
              <span class="category-target-group">
                <strong>{{ group.categoryName }}</strong>
                <small>本组 {{ group.entryCount }} 款</small>
              </span>
              <span class="category-target-value">
                <span>晋级</span>
                <input
                  v-if="currentRound?.status === 'DRAFT' && group.categoryId != null"
                  type="number"
                  min="0"
                  step="1"
                  :max="group.entryCount"
                  :value="group.targetCount ?? ''"
                  placeholder="未填"
                  :aria-label="group.categoryName + '晋级数量'"
                  :aria-invalid="group.targetCount == null || group.targetCount > group.entryCount"
                  @change="commitCategoryTarget(table, group, $event.target)"
                  @keydown.enter.prevent="$event.target.blur()"
                />
                <strong v-else>{{ group.targetCount == null ? '—' : group.targetCount + ' 款' }}</strong>
              </span>
            </label>
            <small v-if="!table.categoryAdvanceTargets?.length && table.targetCount > 0" class="category-target-previous">
              原桌级名额 {{ table.targetCount }} 款
            </small>
          </div>
          <div class="entry-list">
            <article
              v-for="uuid in table.entryUuids"
              :key="uuid"
              class="assigned-entry-card"
            >
              <span class="assigned-entry-name">{{ formatEntryBrief(uuid) }}</span>
              <div class="entry-hover-card" role="tooltip">
                <header>
                  <strong>{{ formatEntryName(getEntry(uuid)) }}</strong>
                  <em>{{ getEntry(uuid)?.shortCode || uuid }}</em>
                </header>
                <dl>
                  <template v-for="item in getEntryHoverRows(uuid)" :key="item.label">
                    <dt>{{ item.label }}</dt>
                    <dd>{{ item.value }}</dd>
                  </template>
                </dl>
              </div>
              <button type="button" @click.stop="$emit('removeEntryFromRoundTable', table.id, uuid)">移除</button>
            </article>
            <p v-if="!table.entryUuids.length">从左侧加入酒款</p>
          </div>
        </article>
        <section v-if="!currentRoundTables.length" class="desk-empty-state">
          <strong>暂无桌次</strong>
          <span>先在右侧新增桌，再分配酒款</span>
        </section>
      </main>

      <aside class="control-panel check-panel">
        <section class="control-section">
          <strong>当前轮次</strong>
          <div class="round-switch" aria-label="当前轮次">
            <button
              v-for="round in displayRounds"
              :key="round.id"
              :class="{ active: round.id === activeRoundId }"
              type="button"
              @click="$emit('selectRound', round.id)"
            >
              {{ round.name }}
            </button>
          </div>
        </section>
        <section class="control-section">
          <strong>分配对象</strong>
          <div class="mode-switch" aria-label="编辑对象">
            <button :class="{ active: allocationMode === 'judges' }" type="button" @click="$emit('update:allocationMode', 'judges')">评审</button>
            <button :class="{ active: allocationMode === 'entries' }" type="button" @click="$emit('update:allocationMode', 'entries')">酒款</button>
            <button :class="{ active: allocationMode === 'overview' }" type="button" @click="$emit('update:allocationMode', 'overview')">总览</button>
          </div>
        </section>
        <section v-if="currentRound?.type === 'RANKING'" class="control-section">
          <strong class="control-title">
            轮次目标
            <span class="help-hint" tabindex="0" role="img" aria-label="查看说明" :data-tooltip="currentRoundTargetHint">i</span>
          </strong>
          <label class="stack-field target-mode-field">
            <select
              :value="currentRoundTargetMode"
              :disabled="currentRound?.status !== 'DRAFT'"
              @change="$emit('updateRoundTargetMode', $event.target.value)"
            >
              <option v-for="option in roundTargetOptions" :key="option.value" :value="option.value">
                {{ option.label }}
              </option>
            </select>
          </label>
        </section>
        <section class="control-section">
          <strong>操作</strong>
          <button v-if="currentRound?.type === 'RANKING' && currentRound?.status === 'DRAFT'" class="add-desk" type="button" @click="$emit('addRoundTable')">
            新增桌
          </button>
          <button
            v-if="currentRound"
            :class="['main-action', { blocked: !canRunPrimaryRoundAction }]"
            type="button"
            :aria-disabled="!canRunPrimaryRoundAction"
            @click="$emit('publishCurrentRound')"
          >
            {{ primaryRoundActionLabel }}
          </button>
        </section>
        <section class="control-section">
          <strong>{{ currentRound?.name }}检查</strong>
          <p v-for="issue in roundValidationIssues" :key="issue" class="warning">
            <Warning />
            <span>{{ issue }}</span>
          </p>
          <p v-for="warning in currentRoundAdvisories" :key="warning" class="warning">
            <Warning />
            <span>{{ warning }}</span>
          </p>
          <p v-if="roundValidationIssues.length === 0 && publishDisabledReason && !currentRound?.isPreparationDraft" class="warning">
            <Warning />
            <span>{{ publishDisabledReason }}</span>
          </p>
          <p v-if="roundValidationIssues.length === 0 && (!publishDisabledReason || currentRound?.isPreparationDraft)" class="ok">
            <CircleCheck />
            <span>{{ currentRound?.isPreparationDraft ? '当前分配会在发布时保存为首轮' : '当前轮次可以发布' }}</span>
          </p>
        </section>
      </aside>
    </section>

    <section v-else class="overview-shell">
      <main class="overview-board">
        <section class="overview-summary">
          <article>
            <span>桌数</span>
            <strong>{{ currentRoundTables.length }}</strong>
          </article>
          <article>
            <span>评审</span>
            <strong>{{ overviewMetrics.assignedJudges }}</strong>
          </article>
          <article>
            <span>酒款</span>
            <strong>{{ overviewMetrics.assignedEntries }} / {{ currentPoolEntries.length }}</strong>
          </article>
          <article :class="{ warning: overviewMetrics.unassignedEntries > 0 }">
            <span>未分配</span>
            <strong>{{ overviewMetrics.unassignedEntries }}</strong>
          </article>
          <article :class="overviewMetrics.issueCount ? 'warning' : 'ok'">
            <span>问题</span>
            <strong>{{ overviewMetrics.issueCount }}</strong>
          </article>
          <article :class="overviewStatusClass">
            <span>状态</span>
            <strong>{{ overviewStatusText }}</strong>
          </article>
        </section>

        <section class="overview-toolbar">
          <div class="overview-toolbar-group">
            <strong>当前轮次</strong>
            <div class="round-switch compact-switch" aria-label="当前轮次">
              <button
                v-for="round in displayRounds"
                :key="round.id"
                :class="{ active: round.id === activeRoundId }"
                type="button"
                @click="$emit('selectRound', round.id)"
              >
                {{ round.name }}
              </button>
            </div>
          </div>
          <div class="overview-toolbar-group">
            <strong>分配对象</strong>
            <div class="mode-switch compact-switch" aria-label="编辑对象">
              <button :class="{ active: allocationMode === 'judges' }" type="button" @click="$emit('update:allocationMode', 'judges')">评审</button>
              <button :class="{ active: allocationMode === 'entries' }" type="button" @click="$emit('update:allocationMode', 'entries')">酒款</button>
              <button :class="{ active: allocationMode === 'overview' }" type="button" @click="$emit('update:allocationMode', 'overview')">总览</button>
            </div>
          </div>
        </section>

        <section class="overview-grid">
          <article
            v-for="table in currentRoundTables"
            :key="table.id"
            :class="['overview-card', { danger: getOverviewTableIssues(table).length }]"
          >
            <header class="overview-card-header">
              <div class="overview-title-block">
                <h3>{{ table.name }}</h3>
                <div class="overview-card-meta">
                  <span>{{ getOverviewJudgeItems(table).length }} 名成员</span>
                  <span>{{ table.entryUuids.length }} 款酒</span>
                  <span v-if="!isFeedbackOnlyScoreRound">{{ getTargetCountLabel(table) }} {{ table.targetCount }}</span>
                </div>
              </div>
              <em :class="getOverviewTableIssues(table).length ? 'warning' : 'ok'">
                {{ getOverviewTableIssues(table).length ? '需处理' : '已就绪' }}
              </em>
            </header>

            <div class="overview-content-grid">
              <section class="overview-block overview-members">
                <div class="overview-block-head">
                  <span>成员</span>
                  <small>{{ formatRoleSummary(table) }}</small>
                </div>
                <ul v-if="getOverviewJudgeItems(table).length" class="overview-member-list">
                  <li
                    v-for="judge in getOverviewJudgeItems(table)"
                    :key="judge.key"
                    class="overview-member-card"
                  >
                    <em :class="`role-${judge.role}`">{{ judge.roleLabel }}</em>
                    <div>
                      <strong>{{ judge.name }}</strong>
                      <p v-if="judge.hasConflict" class="judge-meta" :title="judge.conflictDetail">
                        <span class="judge-meta-conflict">
                          <span v-if="judge.conflictBrewery" class="judge-meta-brewery">{{ judge.conflictBrewery }}</span>
                          <span class="judge-meta-flag">需回避</span>
                        </span>
                      </p>
                    </div>
                  </li>
                </ul>
                <p v-else class="overview-empty">还没有安排成员</p>
              </section>

              <section class="overview-block overview-entries">
                <div class="overview-block-head">
                  <span>酒款</span>
                  <small>{{ formatCategorySummary(table) }}</small>
                </div>
                <ul v-if="getOverviewEntryItems(table).length" class="overview-entry-list">
                  <li
                    v-for="entry in getOverviewEntryItems(table)"
                    :key="entry.uuid"
                    class="overview-entry-card"
                  >
                    <strong>{{ entry.code }}</strong>
                    <div>
                      <small>{{ entry.categoryName }} · {{ entry.style }}</small>
                    </div>
                  </li>
                </ul>
                <p v-else class="overview-empty">还没有分配酒款</p>
              </section>
            </div>

            <p v-if="getOverviewTableIssues(table).length" class="overview-issue">
              <Warning />
              <span>{{ getOverviewTableIssues(table)[0] }}</span>
            </p>
          </article>
        </section>
      </main>
    </section>
  </section>
</template>

<script setup>
import { computed, ref } from 'vue'
import { CircleCheck, Delete, Search, Warning } from '@element-plus/icons-vue'

const props = defineProps({
  saving: { type: Boolean, default: false },
  allocationMode: { type: String, default: 'judges' },
  rounds: { type: Array, required: true },
  activeRoundId: { type: String, default: '' },
  currentRound: { type: Object, default: null },
  currentRoundTables: { type: Array, required: true },
  selectedRoundTable: { type: Object, default: null },
  selectedRoundTableId: { type: String, default: '' },
  editableJudges: Boolean,
  judgeTableForm: { type: Array, required: true },
  roleOptions: { type: Array, required: true },
  roleFilters: { type: Array, required: true },
  judgeFilterCounts: { type: Object, required: true },
  judgeKeyword: { type: String, default: '' },
  judgeRoleFilter: { type: String, default: 'ALL' },
  selectedTableLocalId: { type: [String, Number], default: null },
  selectedRole: { type: String, default: 'CAPTAIN' },
  validationIssues: { type: Array, required: true },
  filteredJudgePool: { type: Array, required: true },
  assignmentsForTable: { type: Function, required: true },
  tableValidationIssues: { type: Function, required: true },
  filteredRoundPool: { type: Array, required: true },
  currentPoolEntries: { type: Array, required: true },
  roundCategoryFilters: { type: Array, required: true },
  roundCategoryFilter: { type: String, default: '全部' },
  roundKeyword: { type: String, default: '' },
  selectedEntryUuids: { type: Array, default: () => [] },
  roundValidationIssues: { type: Array, required: true },
  publishDisabledReason: { type: String, default: '' },
  canPublish: Boolean,
  competitionType: { type: String, default: 'AWARD' },
  getJudge: { type: Function, required: true },
  getJudgeInitial: { type: Function, required: true },
  getJudgeAssignmentSummary: { type: Function, required: true },
  isAssigned: { type: Function, required: true },
  isJudgeActive: { type: Function, required: true },
  getRoundEntryAssignment: { type: Function, required: true },
  getRoundTableIssues: { type: Function, required: true },
  getScoreTableGroups: { type: Function, required: true },
  getRoundTableAdvisories: { type: Function, default: () => [] },
  getBaseTableAdvisories: { type: Function, default: () => [] },
  disabledJudgePool: { type: Array, default: () => [] },
  draggingJudgePublicId: { type: String, default: '' },
})

const emit = defineEmits([
  'update:allocationMode',
  'selectRound',
  'update:judgeKeyword',
  'update:judgeRoleFilter',
  'update:roundKeyword',
  'update:roundCategoryFilter',
  'selectAssignmentTarget',
  'addJudgeToTarget',
  'addJudgeTable',
  'removeJudgeTable',
  'updateJudgeTableName',
  'removeAssignment',
  'saveJudgeDraft',
  'startJudgeDrag',
  'startAssignmentDrag',
  'dropOnRole',
  'clearDrag',
  'dropRoundJudge',
  'dropOnRoundMember',
  'generateFirstRound',
  'toggleEntrySelection',
  'addSelectedToTable',
  'addEntryToSelectedTable',
  'startEntryDrag',
  'openEntryAutoAssign',
  'selectRoundTable',
  'dropEntryOnRoundTable',
  'removeEntryFromRoundTable',
  'updateTableCaptain',
  'updateRoundTableName',
  'updateTableScope',
  'updateTableTarget',
  'updateCategoryTarget',
  'setRoundCaptain',
  'updateRoundTargetMode',
  'addRoundTable',
  'removeRoundTable',
  'addRoundParticipant',
  'removeRoundParticipant',
  'publishCurrentRound',
])

const judgeKeywordModel = computed({
  get: () => props.judgeKeyword,
  set: (value) => emit('update:judgeKeyword', value),
})

const roundKeywordModel = computed({
  get: () => props.roundKeyword,
  set: (value) => emit('update:roundKeyword', value),
})

function isRoundTableNameEditable(table) {
  return Boolean(table && props.currentRound?.status === 'DRAFT')
}

function updateRoundTableName(table, value) {
  if (!isRoundTableNameEditable(table)) return
  emit('updateRoundTableName', table.id, value)
}

function commitRoundTableName(table, value) {
  if (!isRoundTableNameEditable(table)) return
  emit('updateRoundTableName', table.id, value.trim(), { commit: true })
}

function showGroupAdvanceTargets(table) {
  return props.currentRound?.type === 'SCORE' && !isFeedbackOnlyScoreRound.value
    && (table.categoryAdvanceTargets?.length > 0
      || (props.currentRound.status === 'DRAFT' && props.getScoreTableGroups(table).length > 1))
}

function commitCategoryTarget(table, group, input) {
  if (input.validity.badInput || input.validity.rangeUnderflow || input.validity.stepMismatch) {
    input.value = group.targetCount ?? ''
    return
  }
  emit('updateCategoryTarget', table.id, group.categoryId, input.value)
}

const selectedRankingRole = ref(null)
const disabledPoolExpanded = ref(false)

const scoreRoundMemberRoles = [
  { value: 'PROFESSIONAL', label: '专业评审' },
  { value: 'CROSS', label: '跨界评审' },
]
const firstRoundExists = computed(() => props.rounds.some((round) => round.roundNo === 1))
const isFeedbackOnlyScoreRound = computed(() => props.competitionType === 'FEEDBACK_ONLY' && props.currentRound?.type === 'SCORE')
const usesRoundJudgeEditor = computed(() => props.currentRound?.type === 'RANKING'
  || (props.currentRound?.type === 'SCORE' && !props.currentRound?.isPreparationDraft))
const isLiveRoundJudgeChange = computed(() => props.currentRound?.type === 'SCORE'
  ? props.currentRound?.status === 'PUBLISHED'
  : props.currentRound?.status === 'IN_PROGRESS')
const canEditRoundJudges = computed(() => props.currentRound?.status === 'DRAFT' || isLiveRoundJudgeChange.value)
const isJudgeDragActive = computed(() => Boolean(props.draggingJudgePublicId))
const displayRounds = computed(() => {
  if (props.currentRound?.isPreparationDraft && !firstRoundExists.value) return [props.currentRound]
  return props.rounds
})
const canRunPrimaryRoundAction = computed(() => {
  return props.canPublish
})
const primaryRoundActionLabel = computed(() => {
  return props.currentRound?.type === 'SCORE' ? '发布给评审' : '发布给桌长和参与评审'
})
const overviewBaseValidationIssues = computed(() => (usesRoundJudgeEditor.value ? [] : props.validationIssues))
const overviewStatusText = computed(() => {
  if (props.canPublish) return '可发布'
  if (props.currentRound?.isPreparationDraft && props.roundValidationIssues.length === 0 && overviewBaseValidationIssues.value.length === 0) return '预排草稿'
  if (props.publishDisabledReason && props.roundValidationIssues.length === 0 && overviewBaseValidationIssues.value.length === 0) return '预排草稿'
  return '需处理'
})
const overviewStatusClass = computed(() => (props.canPublish ? 'ok' : 'warning'))
const roundTargetOptions = computed(() => {
  if (currentRoundTargetMode.value === 'CHAMPION' || canUseChampionTarget.value) {
    return [
      {
        value: 'TOP_N',
        label: '普通排序轮',
        hint: '继续筛选，锁定后可创建下一轮',
      },
      {
        value: 'MEDALS',
        label: '组别金银铜轮',
        hint: '金奖、银奖、铜奖为可用名额，可按评审结果留空',
      },
      {
        value: 'CHAMPION',
        label: '决赛轮',
        hint: '从进入决赛轮的各组金奖中选出 1 款全场总冠军',
      },
    ]
  }
  return [
    {
      value: 'TOP_N',
      label: '普通排序轮',
      hint: '继续筛选，锁定后可创建下一轮',
    },
    {
      value: 'MEDALS',
      label: '组别金银铜轮',
      hint: '金奖、银奖、铜奖为可用名额，可按评审结果留空',
    },
  ]
})
const canUseChampionTarget = computed(() => {
  const sourceRound = props.rounds.find((round) => round.id === props.currentRound?.sourceRoundId)
  return Boolean(sourceRound?.tables?.some((table) => table.targetMode === 'MEDALS'))
})
const currentRoundTargetMode = computed(() => {
  const modes = new Set(props.currentRoundTables.map((table) => table.targetMode).filter(Boolean))
  if (modes.size === 1) return [...modes][0]
  return 'TOP_N'
})
const currentRoundTargetHint = computed(() => {
  const option = roundTargetOptions.value.find((item) => item.value === currentRoundTargetMode.value)
  if (props.currentRound?.status !== 'DRAFT') return option ? `${option.label}已发布，不能在这里修改` : '当前轮次已发布，不能在这里修改'
  return option?.hint || '草稿阶段可以修改轮次目标'
})
const tableScopeOptions = computed(() => {
  const categories = new Map()
  props.currentPoolEntries.forEach((entry) => {
    if (entry.categoryId == null || !entry.categoryName) return
    categories.set(entry.categoryId, entry.categoryName)
  })
  props.currentRoundTables.forEach((table) => {
    if (table.categoryId == null || !table.categoryName) return
    categories.set(table.categoryId, table.categoryName)
  })
  return [
    { value: 'EMPTY', label: '未指定' },
    { value: 'MIXED', label: '混合' },
    ...[...categories.entries()].map(([id, name]) => ({ value: `CATEGORY:${id}`, label: name })),
  ]
})

const overviewMetrics = computed(() => {
  const assignedEntries = new Set(props.currentRoundTables.flatMap((table) => table.entryUuids)).size
  const assignedJudges = usesRoundJudgeEditor.value
    ? new Set(props.currentRoundTables.flatMap((table) => getRoundJudgeAssignments(table).map((assignment) => assignment.judgePublicId)).filter(Boolean)).size
    : props.currentRound?.type === 'SCORE'
      ? props.judgeTableForm.reduce((sum, table) => sum + props.assignmentsForTable(table).length, 0)
      : props.currentRoundTables.reduce((sum, table) => sum + getRoundMembers(table).length, 0)
  const issueCount = props.roundValidationIssues.length + overviewBaseValidationIssues.value.length + currentRoundAdvisories.value.length
  return {
    assignedEntries,
    assignedJudges,
    unassignedEntries: Math.max(props.currentPoolEntries.length - assignedEntries, 0),
    issueCount,
  }
})
const currentRoundAdvisories = computed(() => {
  const warnings = props.currentRoundTables.flatMap((table) => props.getRoundTableAdvisories(table))
  return [...new Set(warnings)]
})
const baseTableAdvisories = computed(() => {
  const warnings = props.judgeTableForm.flatMap((table) => props.getBaseTableAdvisories(table))
  return [...new Set(warnings)]
})

function getRoundMembers(roundTable) {
  return roundTable?.members || []
}

function isActiveRoundMember(member) {
  return member?.status !== 'REMOVED'
}

function getRemovedRoundMembers(roundTable) {
  return getRoundMembers(roundTable).filter((member) => !isActiveRoundMember(member))
}

function selectRankingTable(tableId) {
  selectedRankingRole.value = null
  emit('selectRoundTable', tableId)
}

function selectRankingRole(tableId, role) {
  selectedRankingRole.value = role
  emit('selectRoundTable', tableId)
}

function isSelectedRankingRole(tableId, role) {
  return props.selectedRoundTableId === tableId && selectedRankingRole.value === role
}

function addJudgeToRankingTarget(judge) {
  const judgePublicId = typeof judge === 'string' ? judge : judge?.publicId
  if (selectedRankingRole.value === 'CAPTAIN') {
    emit('setRoundCaptain', judgePublicId)
    return
  }
  if (props.currentRound?.type === 'SCORE' && ['PROFESSIONAL', 'CROSS'].includes(selectedRankingRole.value)) {
    emit('addRoundParticipant', judgePublicId, selectedRankingRole.value)
    return
  }
  emit('addRoundParticipant', judgePublicId, resolveRoundMemberRole(judge))
}

function dropRankingJudge(tableId, role) {
  selectRankingRole(tableId, role)
  emit('dropRoundJudge', tableId, role)
}

function getRankingParticipants(roundTable) {
  return getRoundMembers(roundTable).filter((member) => isActiveRoundMember(member) && member.role !== 'CAPTAIN')
}

function getScoreRoleMembers(roundTable, role) {
  return getRoundMembers(roundTable)
    .filter((member) => isActiveRoundMember(member) && member.role !== 'CAPTAIN' && normalizeRoundScoreMemberRole(member.role) === role)
}

function isRoundJudgeAssigned(judgePublicId) {
  return props.currentRoundTables.some((table) => (
    table.captainPublicId === judgePublicId
      || getRoundMembers(table).some((member) => isActiveRoundMember(member) && member.judgePublicId === judgePublicId)
  ))
}

function findRoundMembership(judgePublicId) {
  const memberships = []
  props.rounds.forEach((round) => {
    ;(round.tables || []).forEach((table) => {
      if (table.captainPublicId === judgePublicId) {
        memberships.push({ round, table, role: 'CAPTAIN' })
        return
      }
      const member = getRoundMembers(table).find((item) => isActiveRoundMember(item) && item.judgePublicId === judgePublicId)
      if (member) memberships.push({ round, table, role: member.role })
    })
  })
  return memberships
}

function roundMembershipRoleLabel(membership) {
  if (membership.role === 'CAPTAIN') return '桌长'
  return membership.round.type === 'SCORE' ? formatRoundMemberRole(membership.role) : '参与评审'
}

function getRoundJudgeAssignmentPosition(judgePublicId) {
  const memberships = findRoundMembership(judgePublicId)
  if (!memberships.length) return ''
  const current = memberships.find((item) => item.round.id === props.activeRoundId) || memberships[0]
  return `${current.table.name} · ${roundMembershipRoleLabel(current)}`
}

function getRoundJudgeAssignmentDetail(judgePublicId) {
  return findRoundMembership(judgePublicId)
    .map((membership) => `${membership.round.name} ${membership.table.name} · ${roundMembershipRoleLabel(membership)}`)
    .join('；')
}

function canAddRoundJudge(judge) {
  return canEditRoundJudges.value
    && props.selectedRoundTableId
    && props.isJudgeActive(judge)
    && !isRoundJudgeAssigned(judge.publicId)
}

function getRoundJudgeActionLabel(judge) {
  if (!props.isJudgeActive(judge)) return '已停用'
  if (isRoundJudgeAssigned(judge.publicId)) return '已分配'
  if (props.currentRoundTables.some((table) => getRemovedRoundMembers(table).some((member) => member.judgePublicId === judge.publicId))) return '重新加入'
  return '加入'
}

function formatPresenceTime(value) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '已离场'
  return date.toLocaleString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hour12: false })
}

function getRoundEntryStatusLabel(uuid) {
  const tableName = props.getRoundEntryAssignment(uuid)
  return tableName ? `已分配到 ${tableName}` : '未分配'
}

function formatEntryMeta(entry) {
  return [entry?.shortCode, entry?.categoryName, entry?.style].filter(Boolean).join(' · ')
}

function resolveRoundMemberRole(judge) {
  if (props.currentRound?.type !== 'SCORE') return 'PROFESSIONAL'
  if (props.judgeRoleFilter === 'CROSS') return 'CROSS'
  if (props.judgeRoleFilter === 'PROFESSIONAL') return 'PROFESSIONAL'
  const roles = inferJudgeRoles(judge || {})
  return roles.includes('CROSS') && !roles.includes('PROFESSIONAL') ? 'CROSS' : 'PROFESSIONAL'
}

function inferJudgeRoles(judge) {
  const qualification = `${judge?.qualification || ''}${judge?.name || ''}`.toLowerCase()
  const roles = []
  if (qualification.includes('专业') || qualification.includes('酿酒') || qualification.includes('bjcp') || qualification.includes('judge')) roles.push('PROFESSIONAL')
  if (qualification.includes('跨界') || qualification.includes('媒体') || qualification.includes('餐饮') || qualification.includes('大众')) roles.push('CROSS')
  return roles.length ? roles : ['PROFESSIONAL']
}

function formatRoundMemberRole(role) {
  if (role === 'CROSS') return '跨界评审'
  return '专业评审'
}

function normalizeRoundScoreMemberRole(role) {
  return role === 'CROSS' ? 'CROSS' : 'PROFESSIONAL'
}

function getEntry(uuid) {
  return props.currentPoolEntries.find((entry) => entry.uuid === uuid)
}

function formatEntryName(entry) {
  return entry?.name || entry?.uuid || '-'
}

function formatEntryBrief(uuid) {
  const entry = getEntry(uuid)
  const name = formatEntryName(entry)
  const shortCode = entry?.shortCode
  return shortCode ? `${name} ·${shortCode}` : name
}

function getEntryHoverRows(uuid) {
  const entry = getEntry(uuid)
  if (!entry) {
    return [
      { label: '编号', value: uuid },
      { label: '状态', value: '未找到酒款信息' },
    ]
  }
  return [
    { label: '组别', value: entry.categoryName || '未归类' },
    { label: '风格', value: entry.style || '未填写风格' },
    { label: '厂牌', value: entry.breweryCompanyName || '未关联厂牌' },
    { label: '状态', value: formatEntryState(entry) },
    { label: '来源', value: entry.sourceTable || '本轮分配' },
  ]
}

function formatEntryState(entry) {
  if (entry?.status === 'CANCELED') return '已取消'
  if (entry?.refundStatus === 'SUCCESS' || entry?.paymentStatus === 'REFUNDED') return '已退款'
  if (entry?.stored || entry?.status === 'STORED') return '已入库'
  if (entry?.deliveryStatus === 'RECEIVED') return '已收到样品'
  if (entry?.deliveryStatus === 'SUBMITTED') return '已提交送样'
  if (entry?.paymentStatus === 'PAID' || entry?.status === 'REGISTERED') return '已支付'
  if (entry?.status === 'PENDING_PAYMENT' || entry?.paymentStatus === 'UNPAID') return '待支付'
  return entry?.status || '-'
}

function getTargetCountLabel(table) {
  if (isFeedbackOnlyScoreRound.value) return '诊断'
  if (props.currentRound?.type === 'SCORE') return '晋级数量'
  if (table?.targetMode === 'MEDALS') return '奖项名额'
  if (table?.targetMode === 'CHAMPION') return '总冠军'
  return '晋级数量'
}

function isTargetCountFixed(table) {
  return table?.targetMode === 'MEDALS' || table?.targetMode === 'CHAMPION'
}

function getTableScopeValue(table) {
  if (table?.categoryMode === 'MIXED') return 'MIXED'
  if (table?.categoryId != null) return `CATEGORY:${table.categoryId}`
  return 'EMPTY'
}

function getJudgeTable(roundTable) {
  return props.judgeTableForm.find((table) => table.tableName === roundTable.name)
}

function getRoundJudgeAssignments(roundTable) {
  const assignments = []
  const seen = new Set()
  if (roundTable?.captainPublicId) {
    assignments.push({ judgePublicId: roundTable.captainPublicId, role: 'CAPTAIN' })
    seen.add(roundTable.captainPublicId)
  }
  getRoundMembers(roundTable).forEach((member) => {
    if (!isActiveRoundMember(member) || !member?.judgePublicId || seen.has(member.judgePublicId)) return
    assignments.push({
      judgePublicId: member.judgePublicId,
      role: member.role || 'PROFESSIONAL',
    })
    seen.add(member.judgePublicId)
  })
  return assignments
}

function getTableJudgeAssignments(roundTable) {
  if (usesRoundJudgeEditor.value) {
    return getRoundJudgeAssignments(roundTable)
  }
  const judgeTable = getJudgeTable(roundTable)
  if (judgeTable) return props.assignmentsForTable(judgeTable)
  return roundTable.captainPublicId ? [{ judgePublicId: roundTable.captainPublicId, role: 'CAPTAIN' }] : []
}

function getRoleLabel(role) {
  return props.roleOptions.find((option) => option.value === role)?.label || '评审'
}

function formatJudgeQualification(qualification) {
  const text = (qualification || '').trim()
  return text || '未填写资质'
}

function hasJudgeBreweryConflict(judge) {
  return Boolean((judge?.breweryConflictFlag && String(judge?.breweryConflictText || '').trim()) || judge?.phoneBreweryConflictFlag)
}

function hasJudgeConflict(judgePublicId) {
  return hasJudgeBreweryConflict(props.getJudge(judgePublicId))
}

function judgeConflictBrewery(judge, mainText) {
  if (!hasJudgeBreweryConflict(judge)) return ''
  const brewery = String(judge?.phoneConflictBreweryName || '').trim()
    || String(judge?.breweryConflictText || '').trim()
  if (!brewery) return ''
  return String(mainText || '').trim().includes(brewery) ? '' : brewery
}

function getJudgeConflictBrewery(judgePublicId, mainText) {
  return judgeConflictBrewery(props.getJudge(judgePublicId), mainText)
}

function formatJudgeBreweryConflict(judge) {
  if (!hasJudgeBreweryConflict(judge)) return ''
  const items = []
  const manualText = String(judge?.breweryConflictText || '').trim()
  if (manualText) items.push(`需回避：${manualText}`)
  if (judge?.phoneBreweryConflictFlag) {
    items.push(String(judge?.phoneConflictText || '').trim() || '手机号匹配厂商账号')
  }
  return items.join('；')
}

function judgeMetaFull(judge, mainText) {
  return [mainText, formatJudgeBreweryConflict(judge)].filter(Boolean).join(' · ')
}

function getJudgeMetaFull(judgePublicId, mainText) {
  return judgeMetaFull(props.getJudge(judgePublicId), mainText)
}

function getOverviewJudgeItems(roundTable) {
  return getTableJudgeAssignments(roundTable).map((assignment, index) => {
    const judge = props.getJudge(assignment.judgePublicId)
    const role = assignment.role || 'JUDGE'
    return {
      key: assignment.localId || `${assignment.judgePublicId || 'judge'}-${role}-${index}`,
      name: judge?.name || '未知评审',
      hasConflict: hasJudgeBreweryConflict(judge),
      conflictBrewery: judgeConflictBrewery(judge, ''),
      conflictDetail: formatJudgeBreweryConflict(judge),
      initial: props.getJudgeInitial(judge?.name),
      role,
      roleLabel: getRoleLabel(role),
    }
  })
}

function formatJudgeNames(roundTable) {
  const names = getTableJudgeAssignments(roundTable)
    .map((assignment) => props.getJudge(assignment.judgePublicId)?.name)
    .filter(Boolean)
  if (!names.length) return '未安排评审'
  return names.length > 4 ? `${names.slice(0, 4).join(' · ')} +${names.length - 4}` : names.join(' · ')
}

function formatRoleSummary(roundTable) {
  const assignments = getTableJudgeAssignments(roundTable)
  if (!assignments.length) return '桌长0 / 专业0 / 跨界0'
  const counts = assignments.reduce((map, assignment) => {
    map[assignment.role] = (map[assignment.role] || 0) + 1
    return map
  }, {})
  return `桌长${counts.CAPTAIN || 0} / 专业${counts.PROFESSIONAL || 0} / 跨界${counts.CROSS || 0}`
}

function formatEntryCodes(roundTable) {
  const codes = roundTable.entryUuids
    .map((uuid) => getEntry(uuid)?.shortCode || uuid)
    .filter(Boolean)
  if (!codes.length) return '未分配酒款'
  return codes.length > 6 ? `${codes.slice(0, 6).join(' · ')} +${codes.length - 6}` : codes.join(' · ')
}

function getOverviewEntryItems(roundTable) {
  return roundTable.entryUuids.map((uuid) => {
    const entry = getEntry(uuid)
    return {
      uuid,
      code: entry?.shortCode || uuid,
      categoryName: entry?.categoryName || '未归类',
      style: entry?.style || '未填写风格',
    }
  })
}

function formatCategorySummary(roundTable) {
  const map = new Map()
  roundTable.entryUuids.forEach((uuid) => {
    const entry = getEntry(uuid)
    if (!entry?.categoryName) return
    map.set(entry.categoryName, (map.get(entry.categoryName) || 0) + 1)
  })
  if (!map.size) return '暂无组别分布'
  return [...map.entries()].map(([category, count]) => `${category} ${count}`).join(' · ')
}

function getOverviewTableIssues(roundTable) {
  const issues = [...props.getRoundTableIssues(roundTable)]
  issues.push(...props.getRoundTableAdvisories(roundTable))
  if (props.currentRound?.type === 'SCORE' && props.currentRound?.isPreparationDraft) {
    const judgeTable = getJudgeTable(roundTable)
    if (judgeTable) issues.push(...props.tableValidationIssues(judgeTable))
    else issues.push(`${roundTable.name}缺少对应评审桌`)
  }
  return [...new Set(issues)]
}
</script>

<style scoped>
.allocation-workbench,
.allocation-grid,
.resource-panel,
.resource-list,
.table-board,
.check-panel,
.control-section,
.entry-list,
.overview-board,
.overview-grid {
  display: grid;
  gap: 10px;
}

.allocation-workbench {
  position: relative;
  min-height: 0;
  height: 100%;
  max-height: none;
  overflow: hidden;
}

.allocation-workbench.saving {
  cursor: wait;
}

.allocation-save-state {
  position: absolute;
  z-index: 5;
  top: 8px;
  right: 8px;
  padding: 5px 9px;
  border: 1px solid rgba(216, 169, 53, 0.42);
  border-radius: 4px;
  background: #162228;
  color: #f1d58c;
  font-size: 12px;
  line-height: 1;
}

.allocation-workbench.overview-workbench {
  height: auto;
  max-height: none;
  overflow: visible;
}

.allocation-grid {
  min-height: 0;
  height: 100%;
}

.resource-list,
.table-board,
.check-panel,
.overview-board {
  min-height: 0;
  overflow-y: auto;
  overflow-x: hidden;
  scrollbar-width: thin;
  scrollbar-color: rgba(216, 169, 53, 0.46) rgba(255, 255, 255, 0.04);
}

.resource-list::-webkit-scrollbar,
.table-board::-webkit-scrollbar,
.check-panel::-webkit-scrollbar,
.overview-board::-webkit-scrollbar {
  width: 8px;
}

.resource-list::-webkit-scrollbar-track,
.table-board::-webkit-scrollbar-track,
.check-panel::-webkit-scrollbar-track,
.overview-board::-webkit-scrollbar-track {
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.035);
}

.resource-list::-webkit-scrollbar-thumb,
.table-board::-webkit-scrollbar-thumb,
.check-panel::-webkit-scrollbar-thumb,
.overview-board::-webkit-scrollbar-thumb {
  border: 1px solid rgba(9, 16, 20, 0.9);
  border-radius: 999px;
  background: linear-gradient(180deg, rgba(216, 169, 53, 0.64), rgba(216, 169, 53, 0.3));
}

.resource-list::-webkit-scrollbar-thumb:hover,
.table-board::-webkit-scrollbar-thumb:hover,
.check-panel::-webkit-scrollbar-thumb:hover,
.overview-board::-webkit-scrollbar-thumb:hover {
  background: linear-gradient(180deg, rgba(224, 184, 74, 0.78), rgba(216, 169, 53, 0.42));
}

.round-switch,
.mode-switch,
.filter-row,
.bulk-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

button,
input,
select {
  font: inherit;
}

input[type="checkbox"] {
  position: relative;
  width: 16px;
  min-width: 16px;
  height: 16px;
  min-height: 16px;
  margin: 0;
  border: 1px solid rgba(219, 232, 237, 0.2);
  border-radius: 5px;
  appearance: none;
  outline: 0;
  background: rgba(7, 14, 17, 0.78);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.04);
  transition: border-color 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease, transform 0.18s ease;
  cursor: pointer;
}

input[type="checkbox"]:hover {
  border-color: rgba(216, 169, 53, 0.34);
  background: rgba(16, 25, 29, 0.9);
}

input[type="checkbox"]:focus-visible {
  border-color: rgba(224, 184, 74, 0.56);
  box-shadow: 0 0 0 3px rgba(216, 169, 53, 0.12);
}

input[type="checkbox"]:checked {
  border-color: rgba(216, 169, 53, 0.64);
  background: linear-gradient(180deg, rgba(216, 169, 53, 0.24), rgba(216, 169, 53, 0.48));
  box-shadow: inset 0 0 0 1px rgba(255, 248, 220, 0.08), 0 0 0 1px rgba(216, 169, 53, 0.14);
}

input[type="checkbox"]:checked::after {
  content: '';
  position: absolute;
  top: 1px;
  left: 4px;
  width: 4px;
  height: 8px;
  border: solid #fff5d7;
  border-width: 0 2px 2px 0;
  transform: rotate(45deg);
}

button {
  min-height: 34px;
  padding: 0 10px;
  color: #e6edf0;
  border: 1px solid rgba(219, 232, 237, 0.12);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.035);
  cursor: pointer;
}

button:disabled {
  cursor: not-allowed;
  opacity: 0.45;
}

.round-switch button.active,
.mode-switch button.active,
.filter-row button.active,
.main-action {
  color: #e0b84a;
  border-color: rgba(216, 169, 53, 0.32);
  background: rgba(216, 169, 53, 0.08);
  font-weight: 800;
}

.main-action {
  position: relative;
}

.main-action.blocked {
  opacity: 1;
  color: rgba(224, 184, 74, 0.42);
  border-color: rgba(216, 169, 53, 0.16);
  background: rgba(216, 169, 53, 0.045);
}

.allocation-grid {
  grid-template-columns: 320px minmax(0, 1fr) 300px;
  align-items: stretch;
}

.entry-allocation-grid {
  grid-template-columns: minmax(300px, 340px) minmax(420px, 1fr) minmax(280px, 300px);
}

.overview-shell {
  display: grid;
  grid-template-columns: minmax(0, 1fr);
  align-items: stretch;
  gap: 10px;
  min-height: 0;
  height: 100%;
}

.overview-workbench .overview-shell {
  height: auto;
}

.resource-panel,
.desk-card,
.check-panel,
.overview-card {
  min-width: 0;
  padding: 12px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(22, 32, 36, 0.9);
}

.resource-panel,
.check-panel {
  min-height: 0;
}

.entry-allocation-grid .resource-panel {
  display: flex;
  flex-direction: column;
}

.entry-allocation-grid .table-board {
  min-width: 0;
  min-height: 0;
  grid-auto-rows: max-content;
  align-content: start;
}

.entry-allocation-grid .resource-list {
  flex: 1 1 auto;
  min-height: 0;
  align-content: start;
  grid-auto-rows: max-content;
}

.judge-resource-panel {
  grid-template-rows: auto auto minmax(0, 1fr);
}

.judge-resource-panel .resource-list {
  align-content: start;
  grid-auto-rows: max-content;
}

.panel-head,
.desk-card header,
.role-lane header,
.resource-card,
.mini-card,
.desk-warning-line,
.check-panel p,
.desk-header-actions {
  display: flex;
  align-items: center;
}

.panel-head,
.desk-card header,
.role-lane header {
  justify-content: space-between;
  gap: 10px;
}

.desk-header-actions {
  flex: 0 0 auto;
  align-self: start;
  align-items: flex-start;
  gap: 8px;
}

.panel-head span,
small,
em,
.desk-card header span,
dt,
.stack-field span {
  color: #8da1aa;
}

.search-box {
  position: relative;
}

.entry-search-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 8px;
  align-items: center;
}

.entry-add-selected {
  min-width: 58px;
  min-height: 38px;
  padding: 0 12px;
  color: #e0b84a;
  border-color: rgba(216, 169, 53, 0.28);
  background: rgba(216, 169, 53, 0.08);
  font-weight: 850;
  white-space: nowrap;
}

.search-box :deep(svg) {
  position: absolute;
  top: 50%;
  left: 10px;
  width: 16px;
  height: 16px;
  color: #8da1aa;
  transform: translateY(-50%);
}

.search-box input,
.desk-card input,
.stack-field input,
.stack-field select {
  width: 100%;
  box-sizing: border-box;
  min-height: 38px;
  padding: 0 10px;
  color: #e6edf0;
  border: 1px solid rgba(219, 232, 237, 0.14);
  border-radius: 8px;
  outline: 0;
  background: rgba(7, 14, 17, 0.72);
}

.search-box input {
  padding-left: 32px;
}

.filter-row button,
.bulk-row button {
  min-height: 30px;
  color: #8da1aa;
  font-size: 12px;
}

.primary-filter-row {
  margin-bottom: 2px;
}

.filter-row button {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.filter-row button b {
  min-width: 18px;
  color: inherit;
  font-size: 11px;
  font-weight: 700;
  line-height: 18px;
  text-align: center;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.06);
}

.resource-card {
  display: grid;
  grid-template-columns: 34px minmax(0, 1fr) auto;
  gap: 9px;
  padding: 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
}

.resource-card.entry {
  grid-template-columns: 18px minmax(0, 1fr) auto;
  gap: 10px;
  align-items: center;
  padding: 9px 10px;
  min-height: 0;
}

/* 进行中轮次隐藏选择框时保留占位，避免酒款名被挤进 18px 的选择列 */
.entry-select-placeholder {
  width: 18px;
  height: 18px;
}

.resource-card.assigned {
  border-color: rgba(219, 232, 237, 0.075);
  background: rgba(255, 255, 255, 0.014);
}

.resource-card.assigned .avatar,
.resource-card.assigned strong,
.resource-card.assigned small {
  opacity: 0.48;
}

.resource-card.assigned button,
.resource-card.assigned input[type='checkbox'] {
  opacity: 0.55;
}

.resource-card.assigned .assignment-status,
.resource-card.assigned .assign-chip {
  opacity: 1;
}

.assignment-status {
  display: inline-flex;
  align-items: center;
  width: fit-content;
  max-width: 100%;
  min-height: 22px;
  padding: 0 7px;
  border: 1px solid rgba(111, 207, 122, 0.22);
  border-radius: 999px;
  background: rgba(111, 207, 122, 0.08);
  color: #7ee08a;
  font-size: 12px;
  font-style: normal;
  font-weight: 800;
  line-height: 20px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.resource-body {
  display: grid;
  gap: 2px;
  min-width: 0;
}

.resource-card-actions {
  display: grid;
  gap: 6px;
  align-content: center;
}

.resource-card-actions button {
  min-height: 30px;
  padding: 0 8px;
  white-space: nowrap;
}

.resource-body em {
  font-size: 12px;
  color: #6fcf7a;
}

.judge-meta {
  display: flex;
  gap: 6px;
  align-items: baseline;
  margin: 0;
  min-width: 0;
  color: #8da1aa;
  font-size: 12px;
}

.judge-meta-main,
.judge-meta-conflict,
.judge-meta-brewery {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.judge-meta-main {
  flex: 1 1 auto;
}

/* 评审池：资质和「酒厂名 · 需回避」各占一半，酒厂名先截断 */
.resource-card .judge-meta-main {
  max-width: 50%;
}

.judge-meta-conflict {
  display: inline-flex;
  flex: 0 1 auto;
  font-weight: 700;
  color: #f1bd79;
}

.judge-meta-brewery::after {
  content: ' ·';
}

.judge-meta-flag {
  flex: 0 0 auto;
}

/* 桌位卡里的角色名优先完整显示，酒厂名先截断 */
.mini-card .judge-meta-main {
  flex: 0 0 auto;
}

.mini-card .judge-meta-conflict {
  flex: 0 1 auto;
}

.desk-warning-line {
  gap: 7px;
  margin: 0;
  padding: 7px 8px;
  color: #f1bd79;
  border: 1px solid rgba(242, 153, 74, 0.22);
  border-radius: 8px;
  background: rgba(242, 153, 74, 0.08);
  font-size: 12px;
  font-weight: 750;
  line-height: 1.45;
}

.desk-warning-line :deep(svg) {
  width: 15px;
  height: 15px;
  flex: 0 0 auto;
}

.resource-card.selected {
  border-color: rgba(216, 169, 53, 0.34);
}

.resource-card.disabled {
  opacity: 0.52;
}

.pool-group-toggle {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 6px 8px;
  color: rgba(219, 232, 237, 0.66);
  border: 1px dashed rgba(219, 232, 237, 0.18);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.02);
  font-size: 12px;
  font-weight: 800;
  text-align: left;
}

.pool-group-toggle b {
  color: #f1bd79;
}

.pool-group-toggle em {
  margin-left: auto;
  font-style: normal;
  font-weight: 700;
  opacity: 0.72;
}

.avatar {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  color: #e0b84a;
  border: 1px solid rgba(216, 169, 53, 0.24);
  border-radius: 8px;
  background: rgba(216, 169, 53, 0.08);
  font-weight: 900;
}

.avatar.small {
  width: 28px;
  height: 28px;
}

.resource-card div,
.mini-card div {
  display: grid;
  gap: 3px;
  min-width: 0;
}

.entry-meta-line {
  display: block;
  min-width: 0;
  color: #8da1aa;
  font-size: 12px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.assign-chip {
  display: inline-flex;
  align-items: center;
  min-height: 26px;
  max-width: 132px;
  padding: 0 9px;
  color: #7ee08a;
  border: 1px solid rgba(111, 207, 122, 0.22);
  border-radius: 999px;
  background: rgba(111, 207, 122, 0.08);
  font-size: 12px;
  font-weight: 800;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.entry-add-action {
  min-height: 26px;
  padding: 0 10px;
}

.resource-card strong,
.resource-card em,
.mini-card strong,
.entry-list span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.table-board {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  align-content: start;
  align-items: start;
}

.entry-allocation-grid .table-board {
  grid-template-columns: repeat(auto-fit, minmax(360px, 1fr));
}

.judge-board {
  grid-template-columns: 1fr;
  grid-auto-rows: max-content;
}

.desk-card {
  display: grid;
  gap: 8px;
  align-self: start;
}

.desk-card.active {
  border-color: rgba(216, 169, 53, 0.34);
  background: rgba(216, 169, 53, 0.045);
}

.desk-card.danger {
  border-color: rgba(242, 153, 74, 0.26);
}

.desk-card h3,
.overview-card h3,
dl,
dd,
p {
  margin: 0;
}

.desk-card .round-table-name-input,
.overview-card .round-table-name-input {
  width: min(220px, 100%);
  max-width: 220px;
  min-width: 96px;
  min-height: 34px;
  box-sizing: border-box;
  padding: 0 9px;
  color: #f4f7f5;
  border: 1px solid rgba(216, 169, 53, 0.18);
  border-radius: 8px;
  outline: 0;
  background: rgba(7, 14, 17, 0.28);
  font-size: 22px;
  font-weight: 900;
  line-height: 1;
  letter-spacing: 0;
}

.desk-card .round-table-name-input:hover,
.overview-card .round-table-name-input:hover {
  border-color: rgba(216, 169, 53, 0.34);
  background: rgba(7, 14, 17, 0.46);
}

.desk-card .round-table-name-input:focus,
.overview-card .round-table-name-input:focus {
  color: #fff8dc;
  border-color: rgba(224, 184, 74, 0.72);
  background: rgba(7, 14, 17, 0.68);
  box-shadow: 0 0 0 3px rgba(216, 169, 53, 0.12);
}

.desk-card .round-table-name-input::placeholder,
.overview-card .round-table-name-input::placeholder {
  color: #6f848d;
}

.role-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px;
  align-items: start;
}

.removed-member-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-height: 34px;
  padding: 8px 10px;
  border-top: 1px solid rgba(219, 232, 237, 0.1);
  color: #82959d;
  font-size: 12px;
}

.removed-member-strip strong {
  flex: 0 0 auto;
  color: #b8c6cb;
}

.removed-member-strip span {
  padding-left: 8px;
  border-left: 1px solid rgba(219, 232, 237, 0.12);
}

.role-lane {
  display: grid;
  grid-auto-rows: max-content;
  align-content: start;
  align-self: start;
  gap: 6px;
  min-height: 0;
  padding: 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.022);
}

.role-lane.active {
  border-color: rgba(216, 169, 53, 0.34);
}

/* 排序轮只有「桌长 / 参与评审」两条泳道，参与评审占用右侧剩余两列并让成员两人一行 */
.ranking-role-grid .participant-lane {
  grid-column: span 2;
  grid-template-columns: repeat(2, minmax(0, 1fr));
}

.ranking-role-grid .participant-lane > header,
.ranking-role-grid .participant-lane > .role-empty {
  grid-column: 1 / -1;
}

.mini-card {
  display: grid;
  grid-template-columns: 28px minmax(0, 1fr) auto;
  align-items: center;
  gap: 6px;
  min-height: 52px;
  padding: 6px 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
}

/* 拖入评委时，桌内评委卡作为"替换"落点高亮 */
.mini-card.replace-target {
  position: relative;
  border-color: rgba(242, 153, 74, 0.75);
  border-style: dashed;
  background: rgba(242, 153, 74, 0.1);
}

.mini-card.replace-target::after {
  content: '替换';
  position: absolute;
  top: -8px;
  right: 6px;
  padding: 0 6px;
  border-radius: 999px;
  background: #f2994a;
  color: #1a1a1a;
  font-size: 11px;
  font-weight: 800;
  line-height: 16px;
}

.desk-summary {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
  align-items: start;
}

.desk-summary-main {
  display: grid;
  gap: 6px;
  min-width: 0;
}

.desk-summary-side {
  display: flex;
  align-items: flex-start;
  justify-content: flex-end;
  gap: 8px;
}

.desk-name-field {
  display: grid;
  grid-template-columns: 52px minmax(0, 120px);
  gap: 8px;
  align-items: center;
}

.desk-name-field span {
  color: #8da1aa;
  font-size: 14px;
  font-weight: 800;
  white-space: nowrap;
}

.desk-status {
  display: inline-flex;
  align-items: center;
  min-height: 26px;
  padding: 0 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.026);
  font-size: 12px;
  font-style: normal;
  font-weight: 700;
  white-space: nowrap;
}

.desk-status.ok {
  color: #6fcf7a;
  border-color: rgba(111, 207, 122, 0.2);
  background: rgba(111, 207, 122, 0.07);
}

.desk-status.warning {
  color: #f1bd79;
  border-color: rgba(242, 153, 74, 0.22);
  background: rgba(242, 153, 74, 0.08);
}

.role-empty {
  min-height: 52px;
  box-sizing: border-box;
  padding: 10px 2px 2px;
  color: #6f848d;
  font-size: 12px;
  line-height: 1.5;
}

.icon-action {
  display: inline-grid;
  place-items: center;
  width: 34px;
  height: 34px;
  padding: 0;
}

.desk-delete-action {
  flex: 0 0 auto;
  width: 28px;
  height: 28px;
  min-height: 28px;
  color: #f1bd79;
  border-color: rgba(242, 153, 74, 0.22);
  background: rgba(242, 153, 74, 0.06);
}


.desk-delete-action:hover {
  color: #ffd3a6;
  border-color: rgba(242, 153, 74, 0.38);
  background: rgba(242, 153, 74, 0.12);
}

.icon-action :deep(svg),
.check-panel :deep(svg) {
  width: 16px;
  height: 16px;
  flex: 0 0 auto;
}

.desk-delete-action :deep(svg) {
  width: 14px;
  height: 14px;
}

.add-desk {
  color: #e0b84a;
  border-style: dashed;
}

.control-panel {
  align-content: start;
}

.control-section {
  padding-bottom: 10px;
  border-bottom: 1px solid rgba(219, 232, 237, 0.08);
}

.control-section:last-child {
  padding-bottom: 0;
  border-bottom: 0;
}

.control-section > strong {
  font-size: 14px;
}

.control-title {
  display: flex;
  align-items: center;
  gap: 6px;
}

.control-title .help-hint {
  margin-left: 0;
}

.control-section > button,
.control-section .main-action {
  width: 100%;
}

.control-section .round-switch,
.control-section .mode-switch {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.control-section .round-switch {
  grid-template-columns: repeat(auto-fit, minmax(76px, 1fr));
}

.desk-meta,
.overview-card dl {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.desk-meta span,
.desk-category-line,
.inline-scope,
.inline-target,
.entry-list article,
.overview-card dl div {
  padding: 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
}

.entry-desk-header {
  display: grid !important;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 10px;
  align-items: start;
}

.entry-desk-title {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 10px;
  align-items: center;
  min-width: 0;
}

.entry-desk-title h3 {
  flex: 0 0 auto;
  font-size: 22px;
  line-height: 1;
}

.entry-desk-title .round-table-name-input {
  flex: 0 1 220px;
}

.entry-desk-title > span {
  display: inline-flex;
  align-items: center;
  min-height: 26px;
  color: #a9bac2;
  font-size: 14px;
  font-weight: 800;
  white-space: nowrap;
}

.desk-config-row {
  display: grid;
  grid-template-columns: minmax(150px, 220px) minmax(94px, 120px);
  gap: 8px;
  align-items: center;
}

.ranking-config-row {
  grid-template-columns: minmax(248px, 300px);
}

.inline-target {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 58px;
  gap: 8px;
  align-items: center;
}

.inline-scope {
  display: grid;
  grid-template-columns: auto minmax(84px, 126px);
  gap: 6px;
  align-items: center;
}

.compact-target {
  grid-template-columns: minmax(0, 1fr) 46px;
  gap: 6px;
  min-height: 28px;
  padding: 3px 4px 3px 8px;
}

.compact-scope {
  min-height: 28px;
  padding: 3px 4px 3px 8px;
}

.desk-category-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.desk-category-line strong {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.desk-auto-action {
  min-height: 28px;
  padding: 0 10px;
  color: #e0b84a;
  border-color: rgba(216, 169, 53, 0.24);
  background: rgba(216, 169, 53, 0.08);
  font-size: 12px;
  font-weight: 700;
}

.inline-target span,
.inline-scope span {
  color: #8da1aa;
  white-space: nowrap;
}

.target-label {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.target-label > span {
  flex: 0 0 auto;
}

.inline-target input,
.inline-scope select,
.target-scope-select {
  width: 100%;
  box-sizing: border-box;
  min-height: 28px;
  padding: 0 6px;
  color: #e6edf0;
  border: 1px solid rgba(216, 169, 53, 0.24);
  border-radius: 8px;
  outline: 0;
  background: rgba(7, 14, 17, 0.72);
  font-weight: 800;
}

.target-scope-select {
  min-width: 0;
  flex: 1 1 104px;
  padding-right: 18px;
  text-overflow: ellipsis;
}

.inline-target input {
  text-align: center;
}

.category-target-total {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 4px 8px;
  padding-inline: 4px;
  color: #a9bac2;
  font-size: 13px;
}

.category-target-total strong,
.category-target-value strong {
  color: #e0b84a;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.category-targets {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 178px), 1fr));
  gap: 8px;
  margin: 0 0 8px;
}

.category-target-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 8px;
  padding: 8px;
  border: 1px solid var(--line, #2a323b);
  border-radius: 8px;
}

.category-target-group {
  display: grid;
  gap: 2px;
  overflow-wrap: anywhere;
}

.category-target-group small,
.category-target-value > span,
.category-target-previous {
  color: #a9bac2;
  font-size: 12px;
}

.category-target-value {
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
}

.category-target-previous {
  grid-column: 1 / -1;
}

.category-target-row input {
  box-sizing: border-box;
  width: 54px;
  min-height: 32px;
  padding: 4px 5px;
  color: #f2e5b9;
  background: #101719;
  border: 1px solid var(--line, #2a323b);
  border-radius: 6px;
  font: inherit;
  font-variant-numeric: tabular-nums;
}

.category-target-row input:focus-visible {
  outline: 2px solid #e0b84a;
  outline-offset: 1px;
}

.category-target-row input[aria-invalid="true"] {
  border-color: #b97836;
}

.inline-target input:disabled {
  color: #e0b84a;
  border-color: rgba(216, 169, 53, 0.28);
  background: rgba(216, 169, 53, 0.055);
  cursor: not-allowed;
  font-weight: 850;
}

.inline-scope select {
  min-width: 0;
  padding-right: 18px;
  text-overflow: ellipsis;
}

.inline-scope select:disabled {
  opacity: 1;
  cursor: default;
}

.target-scope-select:disabled {
  opacity: 1;
  cursor: default;
}

.entry-list {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px;
}

.entry-list article {
  position: relative;
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 8px;
  align-items: center;
  min-height: 34px;
  padding: 5px 8px;
  overflow: visible;
}

.assigned-entry-card {
  isolation: isolate;
}

.assigned-entry-card:hover,
.assigned-entry-card:focus-within {
  z-index: 40;
  border-color: rgba(216, 169, 53, 0.32);
  background: rgba(216, 169, 53, 0.055);
}

.assigned-entry-name {
  min-width: 0;
}

.entry-hover-card {
  position: absolute;
  z-index: 45;
  top: calc(100% + 8px);
  left: -1px;
  display: grid;
  gap: 8px;
  width: min(320px, 72vw);
  padding: 10px;
  color: #e6edf0;
  border: 1px solid rgba(216, 169, 53, 0.34);
  border-radius: 8px;
  background: rgba(7, 14, 17, 0.98);
  box-shadow: 0 16px 34px rgba(0, 0, 0, 0.44);
  opacity: 0;
  pointer-events: none;
  transform: translateY(-3px);
  transition: opacity 0.14s ease, transform 0.14s ease;
}

.entry-list article:nth-child(2n) .entry-hover-card {
  right: -1px;
  left: auto;
}

.entry-hover-card::before {
  content: '';
  position: absolute;
  top: -5px;
  left: 18px;
  width: 8px;
  height: 8px;
  border-top: 1px solid rgba(216, 169, 53, 0.34);
  border-left: 1px solid rgba(216, 169, 53, 0.34);
  background: rgba(7, 14, 17, 0.98);
  transform: rotate(45deg);
}

.entry-list article:nth-child(2n) .entry-hover-card::before {
  right: 36px;
  left: auto;
}

.assigned-entry-card:hover .entry-hover-card,
.assigned-entry-card:focus-within .entry-hover-card {
  opacity: 1;
  transform: translateY(0);
}

.entry-hover-card header {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  gap: 8px;
  align-items: start;
}

.entry-hover-card header strong {
  color: #f4f8f9;
  font-size: 14px;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.entry-hover-card header em {
  min-height: 22px;
  padding: 0 7px;
  color: #e0b84a;
  border: 1px solid rgba(216, 169, 53, 0.26);
  border-radius: 999px;
  background: rgba(216, 169, 53, 0.08);
  font-size: 12px;
  font-style: normal;
  font-weight: 850;
  line-height: 22px;
  white-space: nowrap;
}

.entry-hover-card dl {
  display: grid;
  grid-template-columns: 42px minmax(0, 1fr);
  gap: 6px 10px;
  padding-top: 8px;
  border-top: 1px solid rgba(219, 232, 237, 0.09);
}

.entry-hover-card dt {
  color: #8da1aa;
  font-size: 12px;
  font-weight: 750;
  line-height: 1.45;
}

.entry-hover-card dd {
  min-width: 0;
  color: #d8e4e8;
  font-size: 12px;
  font-weight: 700;
  line-height: 1.45;
  overflow-wrap: anywhere;
}

.entry-list p {
  grid-column: 1 / -1;
}

.resource-empty,
.desk-empty-state {
  display: grid;
  place-items: center;
  min-height: 140px;
  border: 1px dashed rgba(219, 232, 237, 0.14);
  border-radius: 8px;
  color: #8da1aa;
  background: rgba(255, 255, 255, 0.018);
  font-size: 13px;
  font-weight: 750;
  text-align: center;
}

.desk-empty-state {
  gap: 6px;
  min-height: 220px;
}

.desk-empty-state strong {
  color: #e6edf0;
  font-size: 18px;
}

.desk-empty-state span {
  color: #8da1aa;
}

.entry-list button {
  min-height: 26px;
  padding: 0 8px;
  color: #e0b84a;
}

.stack-field {
  display: grid;
  gap: 6px;
}

.help-hint {
  position: relative;
  display: inline-grid;
  place-items: center;
  width: 16px;
  height: 16px;
  margin-left: 2px;
  color: #a9bac2;
  border: 1px solid rgba(169, 186, 194, 0.55);
  border-radius: 50%;
  font-size: 11px;
  font-style: normal;
  font-weight: 800;
  line-height: 1;
  cursor: help;
  outline: none;
}

.help-hint::after {
  position: absolute;
  z-index: 5;
  bottom: calc(100% + 8px);
  left: 50%;
  width: max-content;
  max-width: 260px;
  padding: 8px 10px;
  color: #e6edf0;
  border: 1px solid rgba(219, 232, 237, 0.14);
  border-radius: 6px;
  background: #1a252a;
  box-shadow: 0 8px 20px rgba(0, 0, 0, 0.28);
  content: attr(data-tooltip);
  font-size: 12px;
  font-weight: 500;
  line-height: 1.45;
  opacity: 0;
  pointer-events: none;
  transform: translate(-50%, 4px);
  transition: opacity 120ms ease, transform 120ms ease;
}

.help-hint:hover::after,
.help-hint:focus-visible::after {
  opacity: 1;
  transform: translate(-50%, 0);
}

.check-panel {
  position: sticky;
  top: 0;
}

.check-panel p {
  gap: 8px;
  padding: 9px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
}

.warning {
  color: #f1bd79;
}

.ok {
  color: #6fcf7a;
}

.check-panel p.advisory-label {
  padding: 0;
  color: rgba(219, 232, 237, 0.5);
  border: 0;
  background: none;
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.03em;
}

.check-panel p.advisory {
  color: rgba(241, 189, 121, 0.84);
  border-style: dashed;
  background: rgba(242, 153, 74, 0.04);
}

.check-panel p.advisory :deep(svg) {
  width: 15px;
  height: 15px;
  flex: 0 0 auto;
}

.overview-card {
  display: grid;
  gap: 0;
  align-self: start;
  padding: 0;
}

.overview-card.danger {
  border-color: rgba(242, 153, 74, 0.3);
}

.overview-board {
  align-content: start;
  grid-auto-rows: max-content;
}

.overview-workbench .overview-board {
  overflow: visible;
}

.overview-grid {
  grid-template-columns: repeat(auto-fit, minmax(500px, 1fr));
  align-content: start;
  align-items: start;
}

.overview-card-header,
.overview-card-meta,
.overview-block-head,
.overview-member-card,
.overview-entry-card,
.overview-issue {
  display: flex;
  align-items: center;
}

.overview-card-header,
.overview-block-head {
  justify-content: space-between;
  gap: 10px;
}

.overview-card-header {
  padding: 12px 12px 10px;
  border-bottom: 1px solid rgba(219, 232, 237, 0.08);
  background: rgba(255, 255, 255, 0.018);
}

.overview-block-head span {
  flex: 0 0 auto;
}

.overview-block-head small {
  min-width: 0;
  text-align: right;
}

.overview-title-block {
  display: grid;
  gap: 5px;
  min-width: 0;
}

.overview-title-block h3 {
  font-size: 20px;
  line-height: 1;
}

.overview-card-meta {
  flex-wrap: wrap;
  gap: 6px;
}

.overview-card-meta span {
  min-height: 22px;
  padding: 0 7px;
  color: #a9bac2;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.026);
  font-size: 12px;
  font-weight: 800;
  line-height: 22px;
}

.overview-card-header > em {
  flex: 0 0 auto;
  min-height: 26px;
  padding: 0 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
  font-style: normal;
  font-weight: 800;
  line-height: 26px;
}

.overview-summary {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: 6px;
}

.overview-summary article,
.overview-block {
  min-width: 0;
}

.overview-summary article {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 8px;
  align-items: baseline;
  padding: 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
}

.overview-summary span,
.overview-block span,
.overview-card small {
  color: #8da1aa;
}

.overview-summary strong {
  color: #e6edf0;
  font-size: 17px;
}

.overview-block {
  display: grid;
  align-content: start;
  gap: 8px;
}

.overview-content-grid {
  display: grid;
  grid-template-columns: minmax(230px, 0.42fr) minmax(360px, 1fr);
  gap: 18px;
  padding: 11px 12px 12px;
}

.overview-entries {
  padding-left: 18px;
  border-left: 1px solid rgba(219, 232, 237, 0.1);
}

.overview-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  justify-content: space-between;
  min-width: 0;
  padding: 8px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.026);
}

.overview-toolbar-group {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  min-width: 0;
}

.overview-toolbar-group strong {
  color: #a9bac2;
  font-size: 13px;
}

.compact-switch button {
  min-height: 28px;
  padding: 0 10px;
}

.overview-member-list,
.overview-entry-list {
  display: grid;
  gap: 5px;
  padding: 0;
  margin: 0;
  list-style: none;
}

.overview-entry-list {
  grid-template-columns: repeat(2, minmax(0, 1fr));
  column-gap: 14px;
  row-gap: 5px;
}

.overview-member-card {
  display: grid;
  grid-template-columns: auto minmax(0, 1fr);
  gap: 8px;
  align-items: center;
  min-width: 0;
  min-height: 30px;
  padding: 5px 0;
  border-top: 1px solid rgba(219, 232, 237, 0.08);
}

.overview-member-card div,
.overview-entry-card div {
  display: grid;
  gap: 1px;
  min-width: 0;
}

.overview-member-card strong,
.overview-entry-card small {
  color: #e6edf0;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.overview-member-card small,
.overview-block-head small {
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.overview-member-card em {
  align-self: center;
  min-height: 24px;
  padding: 0 7px;
  border: 1px solid rgba(219, 232, 237, 0.1);
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.026);
  color: #a9bac2;
  font-size: 12px;
  font-style: normal;
  font-weight: 800;
  line-height: 24px;
  white-space: nowrap;
}

.overview-member-card em.role-CAPTAIN {
  color: #e0b84a;
  border-color: rgba(216, 169, 53, 0.24);
  background: rgba(216, 169, 53, 0.08);
}

.overview-member-card em.role-PROFESSIONAL {
  color: #8ed6ff;
  border-color: rgba(98, 170, 215, 0.2);
  background: rgba(98, 170, 215, 0.08);
}

.overview-member-card em.role-CROSS {
  color: #9be6b0;
  border-color: rgba(111, 207, 122, 0.2);
  background: rgba(111, 207, 122, 0.07);
}

.overview-entry-card {
  display: grid;
  grid-template-columns: minmax(62px, auto) minmax(0, 1fr);
  align-items: center;
  gap: 8px;
  min-width: 0;
  min-height: 30px;
  padding: 5px 0;
  border-top: 1px solid rgba(219, 232, 237, 0.08);
}

.overview-entry-card > strong {
  min-width: 62px;
  max-width: 92px;
  color: #e0b84a;
  font-size: 14px;
  line-height: 1.35;
  overflow-wrap: anywhere;
}

.overview-empty {
  padding: 9px 0 4px;
  color: #6f848d;
  font-size: 13px;
}

.overview-issue {
  gap: 7px;
  padding: 9px 12px;
  border-top: 1px solid rgba(242, 153, 74, 0.2);
  background: rgba(242, 153, 74, 0.07);
  color: #f1bd79;
}

.overview-issue :deep(svg) {
  width: 16px;
  height: 16px;
  flex: 0 0 auto;
}

@media (max-width: 1180px) {
  .allocation-grid,
  .overview-shell,
  .table-board,
  .overview-grid,
  .overview-summary,
  .overview-content-grid,
  .role-grid {
    grid-template-columns: 1fr;
  }

  .ranking-role-grid .participant-lane {
    grid-column: auto;
    grid-template-columns: 1fr;
  }

  .overview-entries {
    padding-left: 0;
    border-left: 0;
  }

  .check-panel {
    position: static;
  }

  .entry-list {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 1440px) {
  .desk-summary {
    grid-template-columns: 1fr;
  }

  .desk-summary-side,
  .desk-role-counts {
    justify-content: flex-start;
  }

  .desk-name-field {
    grid-template-columns: 52px minmax(0, 120px);
  }
}
</style>
