plugins {
    id("twister.spring-conventions")
    id("twister.coverage-gate")
    `java-test-fixtures`
}

dependencies {
    implementation(project(":tw-core"))
    implementation(libs.spring.boot.starter)
    implementation(libs.spring.tx) // a use case is one transaction; the storage is the adapters' matter
    implementation(libs.spring.security.crypto)
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)

    // In-memory ports and port contracts, shared with the modules that implement the ports.
    testFixturesApi(project(":tw-core"))
    testFixturesImplementation(libs.bundles.testing)

    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testImplementation(libs.bundles.testing)
}
