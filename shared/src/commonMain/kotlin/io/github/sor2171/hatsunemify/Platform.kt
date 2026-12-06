package io.github.sor2171.hatsunemify

interface Platform {
    val name: String
}

expect fun getPlatform(): Platform
