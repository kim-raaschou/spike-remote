package spikeremote.desktop

import java.io.File
import java.util.Properties
import spikeremote.remote.ConfigStore
import spikeremote.remote.RemoteConfig

class FileConfigStore(
    private val file: File = File(System.getProperty("user.home"), ".config/spike-remote/config.properties"),
) : ConfigStore {
    override fun load(): RemoteConfig {
        if (!file.exists()) return RemoteConfig()
        val properties = Properties().apply { file.inputStream().use(::load) }
        return RemoteConfig.fromMap(properties.stringPropertyNames().associateWith { properties.getProperty(it) })
    }

    override fun save(config: RemoteConfig) {
        file.parentFile.mkdirs()
        val properties = Properties().apply { config.toMap().forEach { (key, value) -> setProperty(key, value) } }
        file.outputStream().use { properties.store(it, null) }
    }
}
