package com.example.medreminder.ui

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.chip.Chip
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * Material 3 视觉规范与常用组件工厂
 * 配色保持低饱和：灰绿主色 + 中性背景 + 语义化的状态色
 */
object Palette {
    val BG = 0xFFF1F4F2.toInt()
    val SURFACE = Color.WHITE
    val SURFACE_VARIANT = 0xFFEFF3F1.toInt()
    val PRIMARY = 0xFF46605A.toInt()
    val ON_PRIMARY = 0xFFFFFFFF.toInt()
    val PRIMARY_CONTAINER = 0xFFDCE7E3.toInt()
    val TEXT = 0xFF1B2421.toInt()
    val MUTED = 0xFF6C7672.toInt()
    val OUTLINE = 0xFFDCE3E0.toInt()
    val ERROR = 0xFFB3261E.toInt()

    // 早上/晚上标题色块（低饱和）
    val MORNING_TINT = 0xFFF4EDE2.toInt()
    val MORNING_INK = 0xFF8A6430.toInt()
    val EVENING_TINT = 0xFFE9EEF2.toInt()
    val EVENING_INK = 0xFF4A5F70.toInt()

    // 状态徽章
    val DONE_BG = 0xFFE2EFE6.toInt()
    val DONE_FG = 0xFF2F6A46.toInt()
    val ONGOING_BG = 0xFFF4EBDC.toInt()
    val ONGOING_FG = 0xFF8A6430.toInt()
    val PENDING_BG = 0xFFEDF1EF.toInt()
    val PENDING_FG = 0xFF6C7672.toInt()
}

fun Context.dp(value: Int): Int =
    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

fun Context.roundedBg(color: Int, radiusDp: Int = 16, strokeColor: Int? = null, strokeDp: Int = 1): GradientDrawable =
    GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(color)
        if (strokeColor != null) setStroke(dp(strokeDp), strokeColor)
    }

/**
 * Material 卡片：返回 (卡片, 内容容器)。
 * 内容容器是垂直 LinearLayout，调用方直接往里 addView。
 */
fun Context.card(paddingH: Int = 16, paddingV: Int = 16): Pair<MaterialCardView, LinearLayout> {
    val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    val card = MaterialCardView(this).apply {
        radius = dp(20).toFloat()
        cardElevation = dp(2).toFloat()
        strokeWidth = 0
        setCardBackgroundColor(Palette.SURFACE)
        setContentPadding(dp(paddingH), dp(paddingV), dp(paddingH), dp(paddingV))
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) }
        addView(content)
    }
    return card to content
}

/** Material Chip：用于状态徽章和「早/晚/早晚」标签 */
fun Context.chip(text: String, bg: Int, fg: Int, clickable: Boolean = false): Chip =
    Chip(this).apply {
        this.text = text
        textSize = 12f
        chipBackgroundColor = ColorStateList.valueOf(bg)
        setTextColor(fg)
        chipStrokeWidth = 0f
        isCheckable = false
        isClickable = clickable
        isFocusable = clickable
        chipMinHeight = dp(24).toFloat()
        setPadding(0, 0, 0, 0)
    }

fun Context.label(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
    TextView(this).apply {
        this.text = text
        setTextColor(color)
        textSize = size
        if (bold) setTypeface(typeface, Typeface.BOLD)
    }

fun Context.sectionLabel(text: String): TextView =
    label(text, 13f, Palette.MUTED).apply { setPadding(0, 0, 0, dp(6)) }

fun Context.divider(): View = View(this).apply {
    setBackgroundColor(Palette.OUTLINE)
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
    ).apply { topMargin = dp(12); bottomMargin = dp(4) }
}

/** 填充按钮（主操作） */
fun Context.filledButton(text: String, onClick: () -> Unit): MaterialButton =
    baseButton(text, Palette.PRIMARY, Palette.ON_PRIMARY).apply {
        setOnClickListener { onClick() }
    }

/** 柔和按钮（次操作，主色浅底） */
fun Context.tonalButton(text: String, onClick: () -> Unit): MaterialButton =
    baseButton(text, Palette.PRIMARY_CONTAINER, Palette.PRIMARY).apply {
        setOnClickListener { onClick() }
    }

/** 描边按钮 */
fun Context.outlinedButton(text: String, fg: Int = Palette.PRIMARY, onClick: () -> Unit): MaterialButton =
    baseButton(text, Color.TRANSPARENT, fg).apply {
        strokeWidth = dp(1)
        strokeColor = ColorStateList.valueOf(Palette.OUTLINE)
        setOnClickListener { onClick() }
    }

private fun Context.baseButton(text: String, bg: Int, fg: Int): MaterialButton =
    MaterialButton(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 15f
        setTextColor(fg)
        backgroundTintList = ColorStateList.valueOf(bg)
        cornerRadius = dp(14)
        insetTop = 0
        insetBottom = 0
        minHeight = 0
        stateListAnimator = null
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ).apply { bottomMargin = dp(10) }
    }

/**
 * Material 描边输入框
 */
fun Context.outlinedField(
    hint: String,
    value: String = "",
    numeric: Boolean = false,
    heightDp: Int? = null
): Pair<TextInputLayout, TextInputEditText> {
    val layout = TextInputLayout(this).apply {
        // 描边式，但背景透明：让卡片底色透出来，避免出现一块块白底
        boxBackgroundMode = TextInputLayout.BOX_BACKGROUND_OUTLINE
        boxBackgroundColor = Color.TRANSPARENT
        boxStrokeColor = 0xFFD8E1DD.toInt()
        boxStrokeWidth = dp(1)
        boxStrokeWidthFocused = dp(2)
        val r = dp(12).toFloat()
        setBoxCornerRadii(r, r, r, r)
        this.hint = hint
        if (heightDp != null) {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, dp(heightDp)
            )
        }
    }
    val edit = TextInputEditText(this).apply {
        setText(value)
        textSize = 15f
        setTextColor(Palette.TEXT)
        setHintTextColor(Palette.MUTED)
        // 不要清空背景 / padding：TextInputLayout 依赖它们计算浮动标签和输入区高度
        minHeight = dp(48)
        if (numeric) inputType = InputType.TYPE_CLASS_NUMBER
    }
    layout.addView(edit, LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    ))
    return layout to edit
}

/** 兼容旧代码的普通输入框引用 */
fun EditText.textValue(): String = text?.toString()?.trim().orEmpty()

/**
 * 便签纸的装订边：左侧一排圆孔 + 一条竖向边线
 * 作为内容容器的背景绘制，随内容高度自动铺满
 */
class BindingDrawable(ctx: Context) : Drawable() {

    private val density = ctx.resources.displayMetrics.density

    private val holeFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Palette.BG }
    private val holeRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFD6E0DB.toInt()
        style = Paint.Style.STROKE
        strokeWidth = density
    }
    private val ruleLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE4ECE7.toInt()
        strokeWidth = density
    }

    override fun draw(canvas: Canvas) {
        val b = bounds
        // 竖向边线，把装订孔和正文分开
        val lineX = b.left + 31 * density
        canvas.drawLine(lineX, b.top.toFloat(), lineX, b.bottom.toFloat(), ruleLine)

        // 圆孔，从顶部开始等距排列
        val cx = b.left + 15 * density
        val radius = 4.5f * density
        var cy = b.top + 30 * density
        while (cy < b.bottom - 12 * density) {
            canvas.drawCircle(cx, cy, radius, holeFill)
            canvas.drawCircle(cx, cy, radius, holeRing)
            cy += 46 * density
        }
    }

    override fun setAlpha(alpha: Int) {}
    override fun setColorFilter(colorFilter: ColorFilter?) {}
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * 便签卡片：白色纸面 + 左侧装订孔 + 底部垫纸的立体效果。
 * 返回 (外层容器, 可添加内容的列)，调用方把外层容器加到父布局。
 */
fun Context.noteCard(): Pair<FrameLayout, LinearLayout> {
    val content = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(44), dp(16), dp(16), dp(14))
        background = BindingDrawable(this@noteCard)
    }

    val card = MaterialCardView(this).apply {
        radius = dp(18).toFloat()
        cardElevation = dp(2).toFloat()
        strokeWidth = 0
        setCardBackgroundColor(Palette.SURFACE)
        addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
    }

    val root = FrameLayout(this).apply {
        // 右侧和底部留出空间，让底下的"垫纸"露出来
        setPadding(0, 0, dp(3), dp(9))
        background = stackedSheet()
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) }
        addView(card, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT
        ))
    }
    return root to content
}

/** 底下一层错位的浅色纸，制造叠纸的立体感 */
private fun Context.stackedSheet(): Drawable {
    val sheet = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(18).toFloat()
        setColor(0xFFE2E9E5.toInt())
    }
    return LayerDrawable(arrayOf(sheet)).apply {
        setLayerInset(0, dp(5), dp(8), 0, 0)
    }
}

/** 便签事项之间的横线 */
fun Context.ruleLine(): View = View(this).apply {
    setBackgroundColor(0xFFE7EEEA.toInt())
    layoutParams = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, dp(1)
    )
}
