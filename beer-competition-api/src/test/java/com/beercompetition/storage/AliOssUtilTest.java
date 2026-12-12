package com.beercompetition.storage;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class AliOssUtilTest {

    @Test
    void presignsHttpsUrlWithExpiryAndResponseHeaders() {
        AliOssUtil util = new AliOssUtil("oss-cn-beijing.aliyuncs.com",
                "test-access-key", "test-access-secret", "java-xialin");

        FileDownloadTicket ticket = util.presignGet("AWARD_CERTIFICATE/uuid-证书.pdf",
                Duration.ofMinutes(15), true);

        assertThat(ticket.url()).startsWith(
                "https://java-xialin.oss-cn-beijing.aliyuncs.com/AWARD_CERTIFICATE/");
        assertThat(ticket.url()).contains("Expires=");
        assertThat(ticket.url()).contains("OSSAccessKeyId=test-access-key");
        assertThat(ticket.url()).contains("Signature=");
        assertThat(ticket.url()).contains("response-content-disposition=");
        assertThat(ticket.expiresAt()).isAfter(Instant.now());
    }
}
