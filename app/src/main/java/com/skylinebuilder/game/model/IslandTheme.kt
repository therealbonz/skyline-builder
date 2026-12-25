package com.skylinebuilder.game.model

enum class IslandTheme(
    val displayName: String,
    val description: String,
    val unlockLifetimeEarnings: Double,
    val turfLight: Long,
    val turfDark: Long,
    val slabTop: Long,
    val cliffLeft: Long,
    val cliffRight: Long,
    val padLight: Long,
    val padDark: Long,
    val roadBed: Long,
    val roadPaver: Long,
    val treeColors: LongArray,
    val flowerColors: LongArray,
    val ambientPetalColor: Int? = null
) {
    MEADOW(
        displayName = "Green Meadow",
        description = "Lush sunlit grass & cozy woodland trees.",
        unlockLifetimeEarnings = 0.0,
        turfLight = 0xFF8CC973,
        turfDark = 0xFF7FBE67,
        slabTop = 0xFF76B865,
        cliffLeft = 0xFF9C724D,
        cliffRight = 0xFF7B573A,
        padLight = 0xFFD9D2C4,
        padDark = 0xFFD0C9BA,
        roadBed = 0xFF9EA4AD,
        roadPaver = 0xFFC8CDD4,
        treeColors = longArrayOf(0xFF4F9A57, 0xFF5FB05D),
        flowerColors = longArrayOf(0xFFFFE57F, 0xFFFFB2C1)
    ),
    COASTAL(
        displayName = "Coastal Sand",
        description = "Warm golden beach & sandstone cliffs.",
        unlockLifetimeEarnings = 1_000.0,
        turfLight = 0xFFF2DC99,
        turfDark = 0xFFE6CE85,
        slabTop = 0xFFDFC475,
        cliffLeft = 0xFFC9A66B,
        cliffRight = 0xFFA6854F,
        padLight = 0xFFEBE4D6,
        padDark = 0xFFDFD7C8,
        roadBed = 0xFFB8B0A0,
        roadPaver = 0xFFE6DFD0,
        treeColors = longArrayOf(0xFF3E9C7B, 0xFF4DB38A),
        flowerColors = longArrayOf(0xFF63D0F0, 0xFFFFFFFF)
    ),
    CHERRY(
        displayName = "Cherry Blossom",
        description = "Blush sakura petals drifting across moss.",
        unlockLifetimeEarnings = 10_000.0,
        turfLight = 0xFF9BC790,
        turfDark = 0xFF8EBA83,
        slabTop = 0xFF84B079,
        cliffLeft = 0xFFA67B7B,
        cliffRight = 0xFF825D5D,
        padLight = 0xFFF0E4E8,
        padDark = 0xFFE5D7DC,
        roadBed = 0xFFB09FA6,
        roadPaver = 0xFFE6D6DC,
        treeColors = longArrayOf(0xFFF7A8C4, 0xFFFFC1D6),
        flowerColors = longArrayOf(0xFFFFD6E6, 0xFFFFFFFF),
        ambientPetalColor = 0xFFFFB8D2.toInt()
    ),
    WINTER(
        displayName = "Winter Snow",
        description = "Crisp snow, icy cliffs & gentle snowfall.",
        unlockLifetimeEarnings = 50_000.0,
        turfLight = 0xFFF0F6FC,
        turfDark = 0xFFE1ECF7,
        slabTop = 0xFFD9E6F2,
        cliffLeft = 0xFF7B9AB8,
        cliffRight = 0xFF5A7996,
        padLight = 0xFFD9DFE6,
        padDark = 0xFFCBD2DA,
        roadBed = 0xFF8C97A6,
        roadPaver = 0xFFD5DCE6,
        treeColors = longArrayOf(0xFF3F7D6E, 0xFF559485),
        flowerColors = longArrayOf(0xFFA8DCFA, 0xFFFFFFFF),
        ambientPetalColor = 0xFFFFFFFF.toInt()
    );

    fun isUnlocked(lifetimeEarnings: Double): Boolean = lifetimeEarnings >= unlockLifetimeEarnings

    companion object {
        fun fromName(name: String?): IslandTheme =
            entries.firstOrNull { it.name == name } ?: MEADOW
    }
}
