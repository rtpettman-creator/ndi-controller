package com.example.ndicontroller.ui

/** Terms and notices. NDI's SDK license requires the app to bind users to these points and show the notices. */
object LegalText {
    const val NDI_TRADEMARK = "NDI® is a registered trademark of Vizrt NDI AB."

    const val COPYRIGHT = "This app includes the NDI® SDK. Portions Copyright © Vizrt NDI AB. All rights reserved. " +
        "This app is not a product of NDI, and NDI does not sponsor or endorse it."

    val TERMS = """
        By using this app you agree to the following.

        1. The app is provided free of charge and "as is", without warranty of any kind.

        2. You may not modify, reverse engineer, disassemble or decompile the app or any NDI component in it, may not attempt to circumvent any technical limitation in it, and may not remove or alter any proprietary notice or label in it.

        3. The author, NDI (Vizrt NDI AB) and their licensors disclaim all warranties, and are not liable for any direct, indirect, incidental or consequential damages arising from the use of this app, including damage to equipment or injury caused by camera movement. You are responsible for making sure the camera is clear of people and obstacles before moving it.

        4. You will not export or re-export the app in violation of United States export laws and regulations.

        5. NDI® is a registered trademark of Vizrt NDI AB. The NDI components remain the property of NDI and its licensors.
    """.trimIndent()
}
