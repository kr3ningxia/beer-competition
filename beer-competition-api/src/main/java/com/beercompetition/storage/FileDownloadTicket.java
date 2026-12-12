package com.beercompetition.storage;

import java.time.Instant;

/**
 * 浏览器可直接访问的临时文件地址。
 *
 * @param url       带签名的下载地址
 * @param expiresAt 地址失效时间
 */
public record FileDownloadTicket(String url, Instant expiresAt) {
}
