package com.beercompetition.storage;

import com.beercompetition.properties.StorageProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OssFileStorageServiceTest {

    @Test
    void extractsObjectNameFromPublicUrlWithChineseFileName() {
        StorageProperties properties = new StorageProperties();
        properties.setEndpoint("oss-cn-beijing.aliyuncs.com");
        properties.setBucketName("java-xialin");
        properties.setAccessKeyId("test-access-key");
        properties.setAccessKeySecret("test-access-secret");
        OssFileStorageService service = new OssFileStorageService(properties);

        String objectName = service.extractObjectName(
                "https://java-xialin.oss-cn-beijing.aliyuncs.com/AWARD_CERTIFICATE/uuid-证书.pdf");

        assertThat(objectName).isEqualTo("AWARD_CERTIFICATE/uuid-证书.pdf");
    }

    @Test
    void keepsPlainObjectKeyUntouched() {
        StorageProperties properties = new StorageProperties();
        properties.setEndpoint("oss-cn-beijing.aliyuncs.com");
        properties.setBucketName("java-xialin");
        properties.setAccessKeyId("test-access-key");
        properties.setAccessKeySecret("test-access-secret");
        OssFileStorageService service = new OssFileStorageService(properties);

        assertThat(service.extractObjectName("AWARD_CERTIFICATE/uuid-证书.pdf"))
                .isEqualTo("AWARD_CERTIFICATE/uuid-证书.pdf");
    }
}
