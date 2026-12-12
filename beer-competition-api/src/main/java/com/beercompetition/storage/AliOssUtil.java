package com.beercompetition.storage;

import com.aliyun.oss.ClientBuilderConfiguration;
import com.aliyun.oss.HttpMethod;
import com.aliyun.oss.OSS;
import com.aliyun.oss.OSSClientBuilder;
import com.aliyun.oss.common.comm.Protocol;
import com.aliyun.oss.model.GeneratePresignedUrlRequest;
import com.aliyun.oss.model.ResponseHeaderOverrides;

import java.io.IOException;
import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

public class AliOssUtil {

    private final String endpoint;
    private final String accessKeyId;
    private final String accessKeySecret;
    private final String bucketName;

    public AliOssUtil(String endpoint, String accessKeyId, String accessKeySecret, String bucketName) {
        this.endpoint = endpoint;
        this.accessKeyId = accessKeyId;
        this.accessKeySecret = accessKeySecret;
        this.bucketName = bucketName;
    }

    public String upload(String objectName, byte[] bytes) {
        OSS ossClient = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
        try {
            ossClient.putObject(bucketName, objectName, new java.io.ByteArrayInputStream(bytes));
            return "https://" + bucketName + "." + endpoint + "/" + objectName;
        } finally {
            ossClient.shutdown();
        }
    }

    public byte[] download(String objectName) {
        OSS ossClient = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret);
        try (var input = ossClient.getObject(bucketName, objectName).getObjectContent()) {
            return input.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("读取 OSS 文件失败", ex);
        } finally {
            ossClient.shutdown();
        }
    }

    /**
     * 生成浏览器可直连的 GET 签名地址，浏览器不再经过应用服务器下载文件。
     */
    public FileDownloadTicket presignGet(String objectName,
                                         Duration ttl,
                                         boolean inline) {
        ClientBuilderConfiguration config = new ClientBuilderConfiguration();
        config.setProtocol(Protocol.HTTPS);
        OSS ossClient = new OSSClientBuilder().build(endpoint, accessKeyId, accessKeySecret, config);
        try {
            Date expiration = Date.from(Instant.now().plus(ttl));
            GeneratePresignedUrlRequest request =
                    new GeneratePresignedUrlRequest(bucketName, objectName, HttpMethod.GET);
            request.setExpiration(expiration);

            ResponseHeaderOverrides headers = new ResponseHeaderOverrides();
            // 证书对象上传时已带正确的 Content-Type，OSS 不允许在签名 URL 中再次覆盖
            headers.setContentDisposition(inline ? "inline" : "attachment");
            request.setResponseHeaders(headers);

            URL url = ossClient.generatePresignedUrl(request);
            return new FileDownloadTicket(url.toString(), expiration.toInstant());
        } finally {
            ossClient.shutdown();
        }
    }

}
