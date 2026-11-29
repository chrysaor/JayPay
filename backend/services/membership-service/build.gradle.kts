plugins {
    id("jaypay.jpa-service")
    id("jaypay.hexagonal")
}

dependencies {
    implementation(libs.spring.vault.core)
    testImplementation(testFixtures(project(":libs:common")))
}
