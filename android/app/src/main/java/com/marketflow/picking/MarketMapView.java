package com.marketflow.picking;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import java.util.*;
import static com.marketflow.picking.UiTheme.*;

/** Abstract scatter graph. Street numbers only determine relative coordinates, never painted lanes. */
public class MarketMapView extends View {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG), text=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path curve=new Path(); private final RectF cloud=new RectF();
    private final List<Node> nodes=new ArrayList<>();
    private List<RoutePlanner.Stop> route=new ArrayList<>();
    private List<DataStore.StallGroup> groups=new ArrayList<>();
    private int floor=1; private String selected;
    private float cursorX=.5f,cursorY=.58f;
    private boolean dirty=true,placed,dragging,notificationPending;
    private final MapViewport[] views={new MapViewport(),new MapViewport(),new MapViewport()};
    private MapViewport viewport=views[0];
    private float scaleFocusX,scaleFocusY,pinchSpan;
    private boolean multiTouch,panning,cursorCandidate,moved;
    private float lastX,lastY,grabX,grabY;
    public interface OnStallClickListener {void onClick(String code);}
    private OnStallClickListener listener;
    public interface OnGraphChangedListener {void onChanged();}
    public interface OnPositionChangedListener {void onChanged(float x,float y);}
    private OnGraphChangedListener graphListener;
    private OnPositionChangedListener positionListener;
    public MarketMapView(Context c){super(c);setBackgroundColor(BG);setFocusable(true);}
    public void resetView(){viewport.reset();invalidate();}
    public void setOnStallClickListener(OnStallClickListener l){listener=l;}
    public void setOnGraphChangedListener(OnGraphChangedListener l){graphListener=l;}
    public void setOnPositionChangedListener(OnPositionChangedListener l){positionListener=l;}
    public void setState(int floor,float x,float y,boolean placed){this.floor=floor;viewport=views[floor-1];cursorX=x;cursorY=y;this.placed=placed;dragging=false;activePointer=-1;refresh();}
    public String nextCode(){return route.isEmpty()?null:route.get(0).group.code;}
    public int pendingStalls(){int n=0;for(DataStore.StallGroup g:groups)if(g.floor==floor&&!g.allDone())n++;return n;}
    public void refresh(){groups=DataStore.groupedTasks();route=new ArrayList<>();dirty=true;invalidate();
        setContentDescription((floor==3?"其他档口示意图":floor+"楼档口节点图")+"，白色圆点可拖动定位，"+pendingStalls()+"个待办档口；可通过表单页访问完整清单");}
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);dirty=true;}
    private float x(double n){return cloud.left+(float)n*cloud.width();}
    private float y(double n){return cloud.top+(float)n*cloud.height();}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);cloud.set(dp(32),dp(122),getWidth()-dp(32),getHeight()-dp(137));
        if(dirty){layoutNodes();updateRoute(true);dirty=false;if(!notificationPending){notificationPending=true;post(()->{notificationPending=false;if(graphListener!=null)graphListener.onChanged();});}}
        c.save();c.clipRect(0,dp(68),getWidth(),getHeight()-dp(64));c.translate((float)viewport.tx,(float)viewport.ty);c.scale((float)viewport.scale,(float)viewport.scale);
        drawCompass(c);
        drawConnections(c);
        for(Node node:nodes)drawNode(c,node);
        if(nodes.isEmpty()){
            text.setTextAlign(Paint.Align.CENTER);text.setColor(MUTED);text.setTextSize(sp(13));text.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));
            c.drawText(DataStore.TASKS.isEmpty()?"在设置中刷新清单":"本层暂无待办",getWidth()/2f,getHeight()*.3f,text);
        }
        drawCursor(c);
        c.restore();
    }
    private float cursorPx(){return Math.max(dp(18),Math.min(getWidth()-dp(18),cursorX*getWidth()));}
    private float cursorPy(){return Math.max(dp(76),Math.min(getHeight()-dp(78),cursorY*getHeight()));}
    private void updateRoute(boolean optimize){
        double scale=Math.max(1,getWidth());List<RoutePlanner.Stop> points=new ArrayList<>();
        for(Node n:nodes)points.add(new RoutePlanner.Stop(n.group,new RoutePlanner.Point(floor,n.cx/scale,n.cy/scale)));
        route=RoutePlanner.planFrom(points,new RoutePlanner.Point(floor,cursorPx()/scale,cursorPy()/scale),optimize);
    }
    private void drawCompass(Canvas c){
        if(floor==3)return;
        text.setTextAlign(Paint.Align.CENTER);text.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));text.setTextSize(sp(12));text.setColor(alpha(MUTED,165));text.setStyle(Paint.Style.FILL);
        c.drawText("北",getWidth()/2f,dp(104),text);c.drawText("南",getWidth()/2f,getHeight()-dp(102),text);
        c.drawText("西",dp(18),getHeight()/2f+dp(4),text);c.drawText("东",getWidth()-dp(18),getHeight()/2f+dp(4),text);
    }
    private void drawCursor(Canvas c){
        float cx=cursorPx(),cy=cursorPy();
        paint.setStyle(Paint.Style.FILL);paint.setColor(alpha(CYAN,dragging?40:22));c.drawCircle(cx,cy,dp(dragging?25:21),paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1.3f));paint.setColor(alpha(CYAN,190));c.drawCircle(cx,cy,dp(16),paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(TEXT);c.drawCircle(cx,cy,dp(10),paint);
        text.setStyle(Paint.Style.FILL);text.setTextAlign(Paint.Align.CENTER);text.setTextSize(sp(10));text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));text.setColor(BG);c.drawText("我",cx,cy+dp(3.5f),text);
        text.setTypeface(Typeface.create("sans-serif",Typeface.NORMAL));text.setTextSize(sp(10));
        float labelY=cy>getHeight()-dp(115)?cy-dp(29):cy+dp(32);
        drawText(c,placed?"我的位置":"拖动定位",Math.max(dp(32),Math.min(getWidth()-dp(32),cx)),labelY,MUTED);
    }
    private void drawConnections(Canvas c){
        if(route.isEmpty())return;
        float px=cursorPx(),py=cursorPy();
        for(int i=0;i<route.size();i++){
            Node to=find(route.get(i).group.code);if(to==null)continue;
            float dx=to.cx-px,dy=to.cy-py,len=(float)Math.hypot(dx,dy),bend=Math.min(dp(32),len*.15f);
            float nx=len<.1f?0:-dy/len*bend,ny=len<.1f?0:dx/len*bend;
            curve.reset();curve.moveTo(px,py);curve.cubicTo(px+dx*.33f+nx,py+dy*.33f+ny,px+dx*.67f+nx,py+dy*.67f+ny,to.cx,to.cy);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeWidth(dp(i==0?1.8f:1.2f));
            paint.setColor(i==0?alpha(CYAN,180):Color.rgb(50,78,104));c.drawPath(curve,paint);
            if(len>dp(35)){
                float mx=px+dx*.5f+nx*.75f,my=py+dy*.5f+ny*.75f;
                float ux=dx/len,uy=dy/len;curve.reset();curve.moveTo(mx-ux*dp(4)-uy*dp(3),my-uy*dp(4)+ux*dp(3));curve.lineTo(mx+ux*dp(3),my+uy*dp(3));curve.lineTo(mx-ux*dp(4)+uy*dp(3),my-uy*dp(4)-ux*dp(3));c.drawPath(curve,paint);
            }
            px=to.cx;py=to.cy;
        }
    }
    private Node find(String code){for(Node n:nodes)if(n.group.code.equals(code))return n;return null;}
    private void layoutNodes(){
        nodes.clear();
        for(DataStore.StallGroup group:groups){
            if(group.floor!=floor||group.allDone())continue;
            RoutePlanner.Point p=RoutePlanner.pointFor(group);float cx=x(p.x),cy=y(p.y);
            // Spread only overlapping point centers. Preserve nearby labels with fine leader lines.
            for(int attempt=0;attempt<80;attempt++){
                boolean collision=false;for(Node n:nodes)if(Math.hypot(n.cx-cx,n.cy-cy)<dp(24)){collision=true;break;}
                if(!collision)break;
                double angle=attempt*2.39996;float radius=dp(14+attempt*.8f);cx=Math.max(cloud.left,Math.min(cloud.right,x(p.x)+(float)Math.cos(angle)*radius));cy=Math.max(cloud.top,Math.min(cloud.bottom,y(p.y)+(float)Math.sin(angle)*radius));
            }
            text.setTextSize(sp(13));text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
            float width=Math.max(dp(74),text.measureText(group.parsed.display())+dp(12));
            float best=Float.MAX_VALUE,lx=cx,ly=cy-dp(31);
            for(float ty=Math.max(dp(134),cy-dp(110));ty<Math.min(getHeight()-dp(150),cy+dp(110));ty+=dp(12)){
                for(float tx=Math.max(dp(18)+width/2,cx-dp(110));tx<Math.min(getWidth()-dp(18)-width/2,cx+dp(110));tx+=dp(12)){
                    RectF rect=new RectF(tx-width/2,ty-dp(17),tx+width/2,ty+dp(17));boolean overlap=overlapsCompass(rect);
                    for(Node n:nodes)if(RectF.intersects(rect,n.label)||rect.contains(n.cx,n.cy)){overlap=true;break;}
                    if(rect.contains(cx,cy))overlap=true;
                    if(overlap)continue;float score=(tx-cx)*(tx-cx)+1.6f*(ty-(cy-dp(30)))*(ty-(cy-dp(30)));
                    if(score<best){best=score;lx=tx;ly=ty;}
                }
            }
            nodes.add(new Node(group,cx,cy,lx,ly,new RectF(lx-width/2,ly-dp(17),lx+width/2,ly+dp(17))));
        }
    }
    private boolean overlapsCompass(RectF r){
        if(floor==3)return false;
        float center=getWidth()/2f,middle=getHeight()/2f;
        return intersects(r,center-dp(14),dp(88),center+dp(14),dp(112))
                ||intersects(r,center-dp(14),getHeight()-dp(118),center+dp(14),getHeight()-dp(94))
                ||intersects(r,dp(4),middle-dp(12),dp(32),middle+dp(12))
                ||intersects(r,getWidth()-dp(32),middle-dp(12),getWidth()-dp(4),middle+dp(12));
    }
    private boolean intersects(RectF a,float l,float t,float r,float b){return a.left<r&&l<a.right&&a.top<b&&t<a.bottom;}
    private void drawNode(Canvas c,Node n){
        int color=n.group.pendingPickupQuantity()>0?CYAN:PURPLE;boolean next=n.group.code.equals(nextCode());
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(.7f));paint.setColor(alpha(MUTED,65));
        c.drawLine(n.cx,n.cy,n.lx,n.ly+dp(13),paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(alpha(color,next?28:16));c.drawCircle(n.cx,n.cy,dp(next?18:14),paint);
        paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(alpha(color,110));c.drawCircle(n.cx,n.cy,dp(10),paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(color);c.drawCircle(n.cx,n.cy,dp(4.5f),paint);
        if(n.group.pendingPickupQuantity()>0&&n.group.pendingReturnCount()>0){paint.setColor(PURPLE);c.drawCircle(n.cx+dp(6),n.cy-dp(6),dp(3),paint);}
        if(n.group.code.equals(selected)){paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(1));paint.setColor(TEXT);c.drawCircle(n.cx,n.cy,dp(13),paint);}
        text.setTextAlign(Paint.Align.CENTER);text.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));text.setTextSize(sp(13));
        drawText(c,n.group.parsed.display(),n.lx,n.ly-dp(3),TEXT);
        String pickup="拿 "+n.group.pendingPickupQuantity(),returns="退 "+n.group.pendingReturnCount();
        text.setTextSize(sp(10));float split=dp(4);float a=text.measureText(pickup),b=text.measureText(returns),left=n.lx-(a+b+split)/2;
        text.setTextAlign(Paint.Align.LEFT);drawText(c,pickup,left,n.ly+dp(11),CYAN);drawText(c,returns,left+a+split,n.ly+dp(11),PURPLE);
    }
    private void drawText(Canvas c,String value,float px,float py,int color){
        text.setStyle(Paint.Style.STROKE);text.setStrokeWidth(dp(4));text.setColor(BG);c.drawText(value,px,py,text);
        text.setStyle(Paint.Style.FILL);text.setColor(color);c.drawText(value,px,py,text);
    }
    private float downX,downY,oldX,oldY;private boolean oldPlaced;private Node downNode;private int activePointer=-1;
    private Node hitNode(float px,float py){Node best=null;double distance=Double.MAX_VALUE;for(Node n:nodes){double d=Math.hypot(n.cx-px,n.cy-py);if(n.label.contains(px,py))d=0;if(d<dp(23)&&d<distance){distance=d;best=n;}}return best;}
    private void moveCursor(float px,float py,boolean finished){
        cursorX=Math.max(dp(18),Math.min(getWidth()-dp(18),px))/getWidth();cursorY=Math.max(dp(76),Math.min(getHeight()-dp(78),py))/getHeight();placed=true;
        updateRoute(finished);invalidate();if(finished&&positionListener!=null)positionListener.onChanged(cursorX,cursorY);if(graphListener!=null)graphListener.onChanged();
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        int action=e.getActionMasked();
        if(action==MotionEvent.ACTION_POINTER_DOWN){
            multiTouch=true;
            if(dragging){cursorX=oldX;cursorY=oldY;placed=oldPlaced;updateRoute(true);if(graphListener!=null)graphListener.onChanged();}
            dragging=false;cursorCandidate=false;downNode=null;getParent().requestDisallowInterceptTouchEvent(true);
            scaleFocusX=(e.getX(0)+e.getX(1))/2;scaleFocusY=(e.getY(0)+e.getY(1))/2;pinchSpan=(float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0));
        }
        if(action==MotionEvent.ACTION_DOWN){
            activePointer=e.getPointerId(0);downX=lastX=e.getX();downY=lastY=e.getY();oldX=cursorX;oldY=cursorY;oldPlaced=placed;multiTouch=false;panning=false;moved=false;dragging=false;
            float wx=(float)viewport.worldX(downX),wy=(float)viewport.worldY(downY);
            cursorCandidate=Math.hypot(downX-viewport.screenX(cursorPx()),downY-viewport.screenY(cursorPy()))<dp(28);
            grabX=wx-cursorPx();grabY=wy-cursorPy();downNode=cursorCandidate?null:hitNode(wx,wy);return true;
        }
        if(action==MotionEvent.ACTION_CANCEL){if(dragging){cursorX=oldX;cursorY=oldY;placed=oldPlaced;updateRoute(true);}dragging=false;activePointer=-1;invalidate();if(graphListener!=null)graphListener.onChanged();getParent().requestDisallowInterceptTouchEvent(false);return true;}
        if(multiTouch){
            if(action==MotionEvent.ACTION_MOVE&&e.getPointerCount()>=2){
                float fx=(e.getX(0)+e.getX(1))/2,fy=(e.getY(0)+e.getY(1))/2,span=(float)Math.hypot(e.getX(1)-e.getX(0),e.getY(1)-e.getY(0));
                if(pinchSpan>1&&span>1)viewport.zoom(span/pinchSpan,fx,fy);viewport.pan(fx-scaleFocusX,fy-scaleFocusY);pinchSpan=span;scaleFocusX=fx;scaleFocusY=fy;
            }
            if(action==MotionEvent.ACTION_UP){activePointer=-1;multiTouch=false;getParent().requestDisallowInterceptTouchEvent(false);}invalidate();return true;
        }
        if(activePointer<0)return true;
        int index=e.findPointerIndex(activePointer);if(index<0)return true;float px=e.getX(index),py=e.getY(index);
        if(action==MotionEvent.ACTION_MOVE){
            if(Math.hypot(px-downX,py-downY)>ViewConfiguration.get(getContext()).getScaledTouchSlop()){moved=true;dragging=cursorCandidate;panning=!cursorCandidate;}
            if(dragging){getParent().requestDisallowInterceptTouchEvent(true);moveCursor((float)viewport.worldX(px)-grabX,(float)viewport.worldY(py)-grabY,false);}
            else if(panning){getParent().requestDisallowInterceptTouchEvent(true);viewport.pan(px-lastX,py-lastY);invalidate();}
            lastX=px;lastY=py;return true;
        }
        if(action==MotionEvent.ACTION_UP){
            if(dragging){dragging=false;moveCursor((float)viewport.worldX(px)-grabX,(float)viewport.worldY(py)-grabY,true);}
            else if(!moved&&downNode!=null){selected=downNode.group.code;invalidate();performClick();if(listener!=null)listener.onClick(selected);}
            // An empty-space tap or pan only changes the viewport, never the position cursor.
            activePointer=-1;getParent().requestDisallowInterceptTouchEvent(false);
        }return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
    private float dp(float v){return v*getResources().getDisplayMetrics().density;}
    private float sp(float v){return v*getResources().getDisplayMetrics().scaledDensity;}
    private static class Node{
        final DataStore.StallGroup group;final float cx,cy,lx,ly;final RectF label;
        Node(DataStore.StallGroup g,float x,float y,float lx,float ly,RectF r){group=g;cx=x;cy=y;this.lx=lx;this.ly=ly;label=r;}
    }
}
