<template>
  <nav v-if="categories.length > 1" class="category-tabs" aria-label="评审组别">
    <button
      v-for="category in categories"
      :key="scoreCategoryKey(category.categoryId)"
      type="button"
      :class="{ active: scoreCategoryKey(category.categoryId) === activeKey }"
      :aria-pressed="scoreCategoryKey(category.categoryId) === activeKey"
      @click="$emit('select', category.categoryId)"
    >
      {{ category.categoryName }}
    </button>
  </nav>
</template>

<script setup>
import { scoreCategoryKey } from '@/utils/scoreRoundCategories'

defineProps({
  categories: { type: Array, required: true },
  activeKey: { type: String, required: true },
})
defineEmits(['select'])
</script>

<style scoped>
.category-tabs {
  display: grid;
  grid-auto-flow: column;
  grid-auto-columns: minmax(44%, 1fr);
  gap: 8px;
  margin: 12px 0;
  padding: 2px;
  overflow-x: auto;
}

.category-tabs button {
  min-height: 40px;
  padding: 8px 12px;
  color: #344054;
  border: 1px solid #e4e7ec;
  border-radius: 8px;
  background: #fff;
  font: inherit;
  font-weight: 800;
  text-align: left;
  overflow-wrap: anywhere;
}

.category-tabs button.active {
  color: #9a5b26;
  border-color: #9a5b26;
  background: #fff7ec;
  box-shadow: 0 0 0 2px rgba(154, 91, 38, 0.12);
}
</style>
