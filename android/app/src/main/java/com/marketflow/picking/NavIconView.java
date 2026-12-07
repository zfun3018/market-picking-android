package com.marketflow.picking;
import android.content.Context;
import android.graphics.*;
import android.view.View;

public class NavIconView extends View {
    public enum Kind { MAP, FORM, SETTINGS, REFRESH, TABLE, UPLOAD }
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path=new Path();
    private final RectF oval=new RectF();
    private Kind kind=Kind.MAP; private int color=UiTheme.TEXT;
    public NavIconView(Context c){super(c);}
    public void setKind(Kind k){kind=k;invalidate();}
    public void setIconColor(int c){color=c;invalidate();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);
        p.setColor(color);p.setStrokeWidth(1.6f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        path.reset();
        switch(kind){
            case MAP:
                path.moveTo(5,17);path.lineTo(9,6);path.lineTo(19,13);path.lineTo(5,17);c.drawPath(path,p);
                p.setStyle(Paint.Style.FILL);c.drawCircle(5,17,2.5f,p);c.drawCircle(9,6,2.5f,p);c.drawCircle(19,13,2.5f,p);break;
            case FORM:
                for(int i=0;i<3;i++){float y=6+i*6;path.moveTo(3,y);path.lineTo(5,y+2);path.lineTo(8,y-2);c.drawLine(12,y,21,y,p);}c.drawPath(path,p);break;
            case SETTINGS:
                for(int i=0;i<3;i++){float y=5+i*7;float x=i==1?15:8;c.drawLine(3,y,x-3,y,p);c.drawLine(x+3,y,21,y,p);c.drawCircle(x,y,2.5f,p);}break;
            case REFRESH:
                oval.set(4,4,20,20);c.drawArc(oval,-40,270,false,p);path.moveTo(16,3);path.lineTo(20,5);path.lineTo(20,1);c.drawPath(path,p);break;
            case TABLE:
                oval.set(4,3,20,9);c.drawOval(oval,p);c.drawLine(4,6,4,18,p);c.drawLine(20,6,20,18,p);
                oval.set(4,9,20,15);c.drawArc(oval,0,180,false,p);oval.set(4,15,20,21);c.drawArc(oval,0,180,false,p);break;
            case UPLOAD:
                path.moveTo(7,10);path.lineTo(12,5);path.lineTo(17,10);path.moveTo(12,5);path.lineTo(12,17);path.moveTo(4,16);path.lineTo(4,21);path.lineTo(20,21);path.lineTo(20,16);c.drawPath(path,p);break;
        }
        c.restore();
    }
}
