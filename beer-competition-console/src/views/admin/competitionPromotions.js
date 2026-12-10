export function promotionIssue(form, { ignoreIncomplete = false } = {}) {
  if ((form.firstEntryFree || form.buyGiftEnabled) && !isEmpty(form.entryFee) && Number(form.entryFee) === 0) {
    return '免费赛事无需设置首款免费或报几送几'
  }
  if (!form.buyGiftEnabled) return ''
  if (ignoreIncomplete && (isEmpty(form.buyQuantity) || isEmpty(form.giftQuantity))) return ''
  const buy = Number(form.buyQuantity)
  const gift = Number(form.giftQuantity)
  if (!Number.isInteger(buy) || !Number.isInteger(gift) || buy < 1 || gift < 1) {
    return '报、送款数须填写正整数'
  }
  return buy + gift > 20 ? '报送合计不能超过 20 款' : ''
}

function isEmpty(value) {
  return value == null || value === ''
}

export function promotionPayload(form) {
  return {
    firstEntryFree: form.firstEntryFree,
    buyQuantity: form.buyGiftEnabled ? Number(form.buyQuantity) : 0,
    giftQuantity: form.buyGiftEnabled ? Number(form.giftQuantity) : 0,
  }
}
