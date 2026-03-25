package com.example.eyes.data.local

/**
 * 数据库异常类，用于封装数据库操作中的错误。
 * @param message 错误信息描述。
 * @param cause 原始异常（可选，默认为 null）。
 */
class DatabaseException(message: String, cause: Throwable? = null) : Exception(message, cause)