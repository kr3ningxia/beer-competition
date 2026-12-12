package com.beercompetition.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app.storage")
public class StorageProperties {

    private String provider;
    private String localBaseDir;
    private String endpoint;
    private String accessKeyId;
    private String accessKeySecret;
    private String bucketName;
    /**
     * OSS 直连地址有效期，默认 15 分钟，覆盖 PDF 查看器的分段请求。
     */
    private long signedUrlTtlSeconds = 900;
}
