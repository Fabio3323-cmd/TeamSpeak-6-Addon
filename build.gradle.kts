import net.labymod.labygradle.common.internal.labymod.addon.model.AddonPermission

plugins {
    id("net.labymod.labygradle")
    id("net.labymod.labygradle.addon")
}

val versions = providers.gradleProperty("net.labymod.minecraft-versions").get().split(";")

group = "dev.voicepanel"
version = providers.environmentVariable("VERSION").getOrElse("1.0.0")

labyMod {
    defaultPackageName = "dev.voicepanel"

    minecraft {
        registerVersion(versions.toTypedArray()) {
            runs {
                getByName("client") {
                    // When the property is set to true, you can log in with a Minecraft account
                    // devLogin = true
                }
            }
        }
    }

    addonInfo {
        namespace = "tsvoice"
        displayName = "TeamSpeak 6"
        author = "Fabio3323"
        description = "Independent Laby Client widget by Fabio3323. See who is talking in your TeamSpeak 6 channel, with ranks, mute and away icons."
        minecraftVersion = "*"
        version = rootProject.version.toString()
        permission(
            AddonPermission.FILE_SYSTEM,
            AddonPermission.EXTERNAL_SERVERS_ACCESS,
            AddonPermission.EXTERNAL_SERVERS_GET
        )
    }
}

subprojects {
    plugins.apply("net.labymod.labygradle")
    plugins.apply("net.labymod.labygradle.addon")

    group = rootProject.group
    version = rootProject.version

    extensions.findByType(JavaPluginExtension::class.java)?.apply {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}
