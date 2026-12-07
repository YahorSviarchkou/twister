plugins {
    id("twister.spring-conventions")
}

dependencies {
    implementation(project(":tw-core"))
    implementation(project(":tw-workflow")) // the ports this module implements
    implementation(libs.bundles.spring.jpa)
    implementation(libs.mapstruct)
    implementation(libs.spring.boot.flyway) // the backup runs before the migrations
    implementation(libs.hibernate.community.dialects) // StrictSqliteDialect extends it
    implementation(libs.sqlite.jdbc) // SearchFunctionDataSource adds a function to its connections
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.mapstruct.processor)

    testCompileOnly(libs.lombok)
    testAnnotationProcessor(libs.lombok)
    testAnnotationProcessor(libs.mapstruct.processor)
    testImplementation(libs.bundles.testing)
    testImplementation(testFixtures(project(":tw-workflow")))
    testImplementation(libs.spring.boot.data.jpa.test)
}

// The migration test loads the native library of SQLite.
tasks.test {
    jvmArgs("--enable-native-access=ALL-UNNAMED")
}
