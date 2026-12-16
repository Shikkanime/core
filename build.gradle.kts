plugins {
    id("kotlin-linter")
}

kotlinLinter {
    unusedFunctions {
        excludedPaths.addAll(
            "models/src/main/kotlin",
            "media/src/main/kotlin",
            "jobs/src/main/kotlin/impl",
            "admin/src/main/kotlin/usecases/impl"
        )
    }

    conventions {
        forbiddenPathSegments.add("/kotlin/fr/shikkanime/")
        internalPaths.add("database/src/main/kotlin/entities/")

        forbid(
            id = "no-clock-to-local-date-time",
            pattern = "Clock.System.now().toLocalDateTime",
            message = "Use TimeUtils.now() instead of Clock.System.now().toLocalDateTime(...)."
        )
        forbid(
            id = "no-default-expression",
            pattern = "defaultExpression",
            pathPrefixes = setOf("database/src/main/kotlin/entities/"),
            message = "Use clientDefault instead of defaultExpression on Exposed tables."
        )
        forbid(
            id = "no-json-object",
            pattern = "JsonObject",
            pathPrefixes = setOf("jobs/src/main/kotlin/"),
            message = "Use typed @Serializable DTOs instead of JsonObject."
        )
        forbid(
            id = "no-json-element",
            pattern = "JsonElement",
            pathPrefixes = setOf("jobs/src/main/kotlin/"),
            message = "Use typed @Serializable DTOs instead of JsonElement."
        )
    }
}
