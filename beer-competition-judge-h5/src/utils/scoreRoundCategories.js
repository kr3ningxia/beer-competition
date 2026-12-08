import { computed, reactive, toValue, watch } from 'vue'

const selectedByTable = reactive(new Map())

export const scoreCategoryKey = (id) => String(id ?? '')

export function useScoreRoundCategories({ judgeId, tableId, categories, entries }) {
  const tableKey = computed(() => {
    const judge = toValue(judgeId)
    const table = toValue(tableId)
    return judge != null && table != null ? `${judge}:${table}` : null
  })
  const groups = computed(() => toValue(categories) || [])
  const activeCategory = computed(() => {
    const selected = selectedByTable.get(tableKey.value)
    return groups.value.find((group) => scoreCategoryKey(group.categoryId) === selected)
      ?? groups.value[0] ?? null
  })
  const activeCategoryKey = computed(() => scoreCategoryKey(activeCategory.value?.categoryId))
  const visibleEntries = computed(() => {
    const items = toValue(entries) || []
    if (groups.value.length < 2) return items
    return items.filter((entry) => scoreCategoryKey(entry.categoryId) === activeCategoryKey.value)
  })

  function selectCategory(categoryId) {
    if (tableKey.value) selectedByTable.set(tableKey.value, scoreCategoryKey(categoryId))
  }

  watch(activeCategory, (group) => {
    if (group) selectCategory(group.categoryId)
  })

  return { groups, activeCategory, activeCategoryKey, visibleEntries, selectCategory }
}
