plugins {
    alias(libs.plugins.base.jvm.library)
}

// Deliberately has no dependencies at all. The domain layer must stay ignorant
// of Room, Compose, Android and DI — that is what keeps its tests instant and
// its types reusable from anywhere in the graph.
