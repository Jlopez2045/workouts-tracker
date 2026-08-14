plugins {
    alias(libs.plugins.base.android.library)
    alias(libs.plugins.base.android.compose)
}

android {
    namespace = "dev.xrob0t.base.core.designsystem"
}

dependencies {
    api(projects.core.model)
}

// The design system knows Compose and the domain *vocabulary* (:core:model, which
// itself has no dependencies at all) — that is what lets one copy of the muscle
// labels serve every feature. It must never reach into :core:data or a :feature:
// module.
