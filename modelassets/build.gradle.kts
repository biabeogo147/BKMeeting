plugins {
    id("com.android.asset-pack")
}

assetPack {
    packName.set("modelassets")
    dynamicDelivery {
        deliveryType.set("install-time")
    }
}
