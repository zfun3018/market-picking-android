package com.marketflow.picking;
import android.graphics.Color;

final class UiTheme {
    static final int BG=Color.rgb(9,15,27), SURFACE=Color.rgb(17,28,45), RAISED=Color.rgb(23,37,57);
    static final int LINE=Color.rgb(37,51,75), TEXT=Color.rgb(237,245,255), MUTED=Color.rgb(151,170,195);
    static final int CYAN=Color.rgb(85,223,244), PURPLE=Color.rgb(176,154,255), GREEN=Color.rgb(100,221,172);
    static int alpha(int color,int alpha){return Color.argb(alpha,Color.red(color),Color.green(color),Color.blue(color));}
    private UiTheme(){}
}
