plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("modelassets")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}

tasks.configureEach {
    if (name != "clean") {
        dependsOn(":app:prepareQnnAssetPackRepository")
    }
}
