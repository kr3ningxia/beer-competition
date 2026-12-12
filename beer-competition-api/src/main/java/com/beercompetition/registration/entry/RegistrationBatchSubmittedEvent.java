package com.beercompetition.registration.entry;

/**
 * 报名批次提交成功后发布，用于触发主办方即时通知。
 */
public record RegistrationBatchSubmittedEvent(Long batchId) {
}
