package com.rkbapps.gdealz.models

data class FreeDealsFilter(
    val stores: List<String> = emptyList(),
    val types: List<String> = emptyList(),
)
