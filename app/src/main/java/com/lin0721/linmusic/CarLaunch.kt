package com.lin0721.linmusic

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex

private val choices = listOf("classic" to "经典", "halo" to "光环", "sign" to "签名", "none" to "无开屏动画")

@Composable
internal fun CarLaunchSettings() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("car_launch", 0) }
    var selected by remember { mutableStateOf(prefs.getString("style", "classic") ?: "classic") }
    var preview by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        choices.forEach { (key, label) ->
            Row(Modifier.fillMaxWidth().clickable {
                selected = key
                prefs.edit().putString("style",key).apply()
            }.padding(horizontal=16.dp, vertical=9.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(56.dp,36.dp).background(Color(0xff09090b),
                    androidx.compose.foundation.shape.RoundedCornerShape(6.dp)),contentAlignment=Alignment.Center) {
                    when(key) {
                        "classic" -> Image(painterResource(R.drawable.car_startup_brand),null,Modifier.size(34.dp))
                        "halo" -> Canvas(Modifier.size(23.dp)) { drawCircle(Color.Cyan,style=androidx.compose.ui.graphics.drawscope.Stroke(2f)) }
                        "sign" -> Text("Melodia",color=Color(0xffdfbfff),fontStyle=FontStyle.Italic,fontSize=10.sp)
                        else -> Text("—", color=Color.Gray)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Text(label,Modifier.weight(1f),color=MaterialTheme.colorScheme.onSurface)
                if (key == selected) Text("✓",color=MaterialTheme.colorScheme.primary,fontSize=20.sp)
            }
        }
        TextButton(onClick={preview=true},enabled=selected!="none",modifier=Modifier.fillMaxWidth()) { Text("预览开屏动画") }
    }
    if (preview) Dialog(onDismissRequest={preview=false}, properties=DialogProperties(usePlatformDefaultWidth=false,decorFitsSystemWindows=false)) {
        CarLaunch(selected) { preview=false }
    }
}

@Composable
internal fun CarLaunch(style: String, done: () -> Unit = {}) {
    val time = remember { Animatable(0f) }
    var visible by remember { mutableStateOf(true) }
    if (!visible) return
    val finish by rememberUpdatedState(done)
    LaunchedEffect(style) {
        time.animateTo(1f, tween(if (style=="sign") 1300 else 940, easing=LinearEasing))
        visible=false
        finish()
    }
    val accent = when(style) {
        "sign" -> Color(0xffb796ff)
        "halo" -> Color(0xff44ddff)
        else -> Color(0xffff1540)
    }
    Box(Modifier.fillMaxSize().zIndex(20f).graphicsLayer {
        alpha=((1f-time.value)/.19f).coerceIn(0f,1f)
    }.background(Color(0xff060609)).clickable(interactionSource=remember { androidx.compose.foundation.interaction.MutableInteractionSource() },indication=null) { visible=false; finish() },
        contentAlignment=Alignment.Center) {
        Canvas(Modifier.size(300.dp)) {
            val p=(time.value*2f).coerceAtMost(1f)
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha=.22f*p),Color.Transparent)), radius=size.minDimension/2f)
            if(style=="halo") drawArc(accent,-90f,360f*p,false,topLeft=androidx.compose.ui.geometry.Offset(size.width*.23f,size.height*.23f),
                size=androidx.compose.ui.geometry.Size(size.width*.54f,size.height*.54f),
                style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(),cap=StrokeCap.Round))
        }
        if(style=="sign") {
            Text("Melodia",color=Color(0xfff2e6ff),fontSize=53.sp,fontFamily=FontFamily.Cursive,
                fontStyle=FontStyle.Italic,modifier=Modifier.graphicsLayer {
                    clip=true
                    shape=RevealText((time.value/.64f).coerceIn(0f,1f))
                }.padding(horizontal=8.dp))
        } else Image(painterResource(R.drawable.car_startup_brand),"Melodia",Modifier.size(192.dp).graphicsLayer {
            val p=(time.value/.42f).coerceAtMost(1f)
            alpha=p
            scaleX=.84f+.16f*p
            scaleY=scaleX
        })
    }
}

private class RevealText(val amount:Float): Shape {
    override fun createOutline(size:androidx.compose.ui.geometry.Size,layoutDirection:LayoutDirection,density:Density) =
        Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f,0f,size.width*amount,size.height))
}
