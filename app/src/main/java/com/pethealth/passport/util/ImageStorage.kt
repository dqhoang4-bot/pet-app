package com.pethealth.passport.util

interface ImageStorage {
    fun copyToInternal(uriString: String): String?
    fun delete(uriString: String?)
}

object DirectImageStorage : ImageStorage {
    override fun copyToInternal(uriString: String): String = uriString
    override fun delete(uriString: String?) = Unit
}
