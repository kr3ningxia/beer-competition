package com.beercompetition.storage;

import java.time.Duration;
import java.util.Optional;

public interface FileStorageService {

    String upload(String businessType, String fileName, byte[] bytes);

    byte[] download(String storagePath);

    /**
     * 生成浏览器可直连的临时下载地址。本地存储默认不支持，由调用方回退到下载接口。
     *
     * @param storagePath 存储路径或对象地址
     * @param ttl         地址有效期
     * @param inline      true 为预览，false 为附件下载
     */
    default Optional<FileDownloadTicket> presignDownload(String storagePath,
                                                         Duration ttl,
                                                         boolean inline) {
        return Optional.empty();
    }
}
