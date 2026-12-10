<template>
  <div class="promotion-fields">
    <label class="tier-toggle" :class="{ enabled: form.firstEntryFree }">
      <span>首款免费</span>
      <el-switch v-model="form.firstEntryFree" aria-label="首款免费" :disabled="disabled" />
    </label>
    <label class="quantity-mode">
      <span>数量优惠</span>
      <el-select
        v-model="quantityMode"
        class="quantity-select"
        popper-class="competition-promotion-popper"
        aria-label="数量优惠"
        :disabled="disabled"
      >
        <el-option label="无" value="none" />
        <el-option label="阶梯报名费" value="tier" />
        <el-option label="报几送几" value="gift" />
      </el-select>
    </label>
    <div v-if="form.buyGiftEnabled" class="gift-quantities">
      <label>报 <input v-model.number="form.buyQuantity" aria-label="收费款数" type="number" min="1" max="19" step="1" :disabled="disabled" /> 款</label>
      <label>送 <input v-model.number="form.giftQuantity" aria-label="赠送款数" type="number" min="1" max="19" step="1" :disabled="disabled" /> 款</label>
    </div>
    <p v-if="!disabled && issue" class="promotion-error" role="status">{{ issue }}</p>
  </div>
</template>

<script setup>
import { computed } from 'vue'
import { promotionIssue } from '../competitionPromotions'

const props = defineProps({
  form: { type: Object, required: true },
  disabled: Boolean,
})

const quantityMode = computed({
  get: () => props.form.tierPricingEnabled ? 'tier' : props.form.buyGiftEnabled ? 'gift' : 'none',
  set: (mode) => {
    props.form.tierPricingEnabled = mode === 'tier'
    props.form.buyGiftEnabled = mode === 'gift'
  },
})
const issue = computed(() => promotionIssue(props.form, { ignoreIncomplete: true }))
</script>

<style scoped src="../competitionFeeControls.css"></style>

<style scoped>
.promotion-fields {
  display: grid;
  justify-items: start;
  gap: 12px;
}

.quantity-mode,
.gift-quantities,
.gift-quantities label {
  display: flex;
  align-items: center;
  gap: 12px;
  color: var(--muted);
}

.quantity-select {
  width: 160px;
  --el-color-primary: var(--gold-soft);
  --el-border-color: var(--line);
  --el-disabled-bg-color: rgba(255, 255, 255, 0.025);
  --el-disabled-border-color: var(--line);
}

.quantity-select :deep(.el-select__wrapper),
.gift-quantities input {
  min-height: 42px;
  padding: 0 12px;
  color: var(--text);
  border: 1px solid var(--line);
  border-radius: 8px;
  background: rgba(255, 255, 255, 0.04);
  box-shadow: none;
}

.quantity-select :deep(.el-select__wrapper:not(.is-disabled):hover),
.quantity-select :deep(.el-select__wrapper.is-focused),
.gift-quantities input:enabled:hover,
.gift-quantities input:focus-visible {
  border-color: rgba(216, 169, 53, 0.36);
  box-shadow: 0 0 0 2px rgba(216, 169, 53, 0.08);
}

.quantity-select :deep(.el-select__placeholder) {
  color: var(--text);
}

.quantity-select :deep(.el-select__caret),
.quantity-select :deep(.is-disabled .el-select__placeholder) {
  color: var(--muted);
}

.gift-quantities {
  flex-wrap: wrap;
  column-gap: 18px;
}

.gift-quantities input {
  box-sizing: border-box;
  width: 78px;
  color-scheme: dark;
  font: inherit;
  font-variant-numeric: tabular-nums;
  outline: none;
}

.gift-quantities input:disabled,
.quantity-select :deep(.el-select__wrapper.is-disabled) {
  color: var(--muted);
  background: rgba(255, 255, 255, 0.025);
  box-shadow: none;
  cursor: not-allowed;
}

.promotion-error {
  margin: 0;
  color: #ffb4aa;
  font-size: 12px;
  line-height: 1.3;
}

:global(.competition-promotion-popper.el-popper) {
  --el-bg-color-overlay: #10191d;
  --el-border-color-light: rgba(219, 232, 237, 0.12);
  --el-text-color-regular: #e6edf0;
  --el-color-primary: #e0b84a;
  --el-fill-color-light: rgba(216, 169, 53, 0.08);
  box-shadow: 0 18px 42px rgba(0, 0, 0, 0.36);
}

:global(.competition-promotion-popper .el-select-dropdown__item) {
  height: 36px;
  padding: 0 14px;
  line-height: 36px;
}

:global(.competition-promotion-popper .el-select-dropdown__item.is-selected) {
  background: rgba(216, 169, 53, 0.11);
}
</style>
