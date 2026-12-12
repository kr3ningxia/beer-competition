package com.beercompetition.storage;

import com.beercompetition.properties.StorageProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@ConditionalOnProperty(prefix = "app.storage", name = "provider", havingValue = "oss")
public class OssFileStorageService implements FileStorageService {

    private final AliOssUtil aliOssUtil;

    public OssFileStorageService(StorageProperties storageProperties) {
        this.aliOssUtil = new AliOssUtil(
                storageProperties.getEndpoint(),
                storageProperties.getAccessKeyId(),
                storageProperties.getAccessKeySecret(),
                storageProperties.getBucketName()
        );
    }

    @Override
    public String upload(String businessType, String fileName, byte[] bytes) {
        String objectName = businessType + "/" + UUID.randomUUID() + "-" + fileName;
        return aliOssUtil.upload(objectName, bytes);
    }

    @Override
    public byte[] download(String storagePath) {
        return aliOssUtil.download(extractObjectName(storagePath));
    }

    @Override
    public Optional<FileDownloadTicket> presignDownload(String storagePath,
                                                        Duration ttl,
                                                        boolean inline) {
        try {
            return Optional.of(aliOssUtil.presignGet(extractObjectName(storagePath), ttl, inline));
        } catch (RuntimeException ex) {
            log.warn("生成 OSS 直连地址失败，storagePath={}", storagePath, ex);
            return Optional.empty();
        }
    }

    String extractObjectName(String storagePath) {
        int schemeIndex = storagePath.indexOf("://");
        if (schemeIndex < 0) {
            return storagePath;
        }
        int pathIndex = storagePath.indexOf('/', schemeIndex + 3);
        if (pathIndex < 0) {
            return storagePath;
        }
        String path = storagePath.substring(pathIndex + 1);
        int queryIndex = path.indexOf('?');
        return queryIndex >= 0 ? path.substring(0, queryIndex) : path;
    }
}
