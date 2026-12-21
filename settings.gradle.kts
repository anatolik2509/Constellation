rootProject.name = "Constellation"

include(":core", ":webui", ":gradle-plugin", ":cli")
project(":core").projectDir = file("modules/core")
project(":webui").projectDir = file("modules/webui")
project(":gradle-plugin").projectDir = file("modules/gradle-plugin")
project(":cli").projectDir = file("modules/cli")
