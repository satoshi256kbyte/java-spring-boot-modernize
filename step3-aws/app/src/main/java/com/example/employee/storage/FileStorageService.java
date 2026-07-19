package com.example.employee.storage;

import java.io.InputStream;

public interface FileStorageService {

    /**
     * ファイルを保存する。
     *
     * @param key ファイルのキー（パス）
     * @param inputStream ファイルの内容
     * @param contentType MIME タイプ
     * @param size ファイルサイズ（バイト）
     */
    void store(String key, InputStream inputStream, String contentType, long size);

    /**
     * ファイルを取得する。
     *
     * @param key ファイルのキー（パス）
     * @return ファイルの内容
     */
    InputStream load(String key);

    /**
     * ファイルを削除する。
     *
     * @param key ファイルのキー（パス）
     */
    void delete(String key);

    /**
     * ファイルが存在するか確認する。
     *
     * @param key ファイルのキー（パス）
     * @return 存在する場合 true
     */
    boolean exists(String key);
}
