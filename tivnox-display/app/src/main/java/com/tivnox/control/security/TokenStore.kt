package com.tivnox.control.security

interface TokenStore {
    fun read(): String?
    fun write(token: String)
    fun clear()
}
