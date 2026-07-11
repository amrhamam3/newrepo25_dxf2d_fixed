package com.amr3d.preview.pro

/**
 * تمثيل حقيقي ثنائي الأبعاد لعناصر DXF (خطوط / دوائر / أقواس / بوليلاين)
 * بدون أي تحويل وهمي إلى شبكة ثلاثية الأبعاد — بيتعرض بكانفاس 2D حقيقي
 * زي شاشة الرسم في الأوتوكاد بالظبط.
 */
data class DxfLine(val x1: Float, val y1: Float, val x2: Float, val y2: Float)
data class DxfArc(val cx: Float, val cy: Float, val r: Float, val startDeg: Float, val endDeg: Float)
data class DxfCircle(val cx: Float, val cy: Float, val r: Float)

data class DxfModel(
    val lines: List<DxfLine>,
    val arcs: List<DxfArc>,
    val circles: List<DxfCircle>,
    val minX: Float, val minY: Float,
    val maxX: Float, val maxY: Float,
    val entityCount: Int
)
