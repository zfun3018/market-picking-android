package com.marketflow.picking;

import android.app.*;
import android.content.SharedPreferences;
import android.content.Intent;
import android.net.Uri;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.math.BigDecimal;
import java.text.SimpleDateFormat;
import java.util.*;
import static com.marketflow.picking.UiTheme.*;

public class MainActivity extends Activity {
    private SharedPreferences preferences;
    private FeishuSync sync;
    private MarketMapView map;
    private final List<View> pages=new ArrayList<>();
    private final List<TextView> tabLabels=new ArrayList<>();
    private final List<NavIconView> tabIcons=new ArrayList<>();
    private final List<LinearLayout> tabItems=new ArrayList<>();
    private final TextView[] floors=new TextView[3], floorBadges=new TextView[3], filters=new TextView[3];
    private LinearLayout formList,settingsList;
    private TextView nextStop,mapCount;
    private Dialog sheet;
    private LinearLayout sheetBody;
    private String sheetCode;
    private int floor=1,filter=0,currentTab=0;
    private boolean busy;

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);configureWindow();
        preferences=getSharedPreferences("picking_settings",MODE_PRIVATE);
        floor=preferences.getInt("floor_v04",1);if(floor<1||floor>3)floor=1;
        sync=new FeishuSync(this);sync.restore();
        LinearLayout root=column();root.setBackgroundColor(BG);root.setFitsSystemWindows(true);
        FrameLayout content=new FrameLayout(this);root.addView(content,new LinearLayout.LayoutParams(-1,0,1));
        pages.add(buildNavigation());pages.add(buildForm());pages.add(buildSettings());
        for(View page:pages)content.addView(page,new FrameLayout.LayoutParams(-1,-1));
        root.addView(buildTabs(),new LinearLayout.LayoutParams(-1,dp(66)));
        setContentView(root);refreshAll();showTab(0);
    }
    private void configureWindow(){
        Window w=getWindow();w.setStatusBarColor(BG);w.setNavigationBarColor(BG);
        if(Build.VERSION.SDK_INT>=29){w.setStatusBarContrastEnforced(false);w.setNavigationBarContrastEnforced(false);}
        if(Build.VERSION.SDK_INT>=30)w.setDecorFitsSystemWindows(true);
        w.getDecorView().post(()->{
            if(Build.VERSION.SDK_INT>=30&&w.getInsetsController()!=null)w.getInsetsController().setSystemBarsAppearance(0,
                    WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            else w.getDecorView().setSystemUiVisibility(0);
        });
    }
    private FrameLayout buildNavigation(){
        FrameLayout page=new FrameLayout(this);page.setBackgroundColor(BG);
        map=new MarketMapView(this);map.setOnStallClickListener(this::showStall);page.addView(map,new FrameLayout.LayoutParams(-1,-1));
        map.setOnGraphChangedListener(this::updateNavigationStatus);
        map.setOnPositionChangedListener((x,y)->sync.saveCursor(floor,x,y));
        LinearLayout top=row();top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout segment=row();segment.setPadding(dp(3),dp(3),dp(3),dp(3));segment.setBackground(shape(SURFACE,14,LINE));
        for(int i=0;i<3;i++){
            final int f=i+1;FrameLayout tab=new FrameLayout(this);
            floors[i]=button(f==3?"其他":f+"F",13);floors[i].setPadding(0,dp(9),0,0);
            floors[i].setOnClickListener(v->setFloor(f));tab.addView(floors[i],new FrameLayout.LayoutParams(-1,-1));
            TextView badge=label("",10,Color.WHITE,true);badge.setGravity(Gravity.CENTER);badge.setPadding(dp(5),0,dp(5),0);badge.setMinWidth(dp(18));badge.setMaxWidth(dp(62));badge.setSingleLine(true);
            badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);badge.setBackground(shape(Color.rgb(231,66,86),9,Color.TRANSPARENT));
            if(Build.VERSION.SDK_INT>=26)badge.setAutoSizeTextTypeUniformWithConfiguration(7,10,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            floorBadges[i]=badge;FrameLayout.LayoutParams bp=new FrameLayout.LayoutParams(-2,dp(18),Gravity.TOP|Gravity.END);tab.addView(badge,bp);
            segment.addView(tab,new LinearLayout.LayoutParams(dp(62),dp(46)));
        }
        top.addView(segment);top.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        mapCount=label("",12,MUTED,false);top.addView(mapCount);
        TextView reset=button("回正",11);reset.setTextColor(CYAN);reset.setOnClickListener(v->map.resetView());top.addView(reset,lp(dp(44),dp(44),10,0,0,0));
        FrameLayout.LayoutParams tp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);tp.setMargins(dp(18),dp(14),dp(20),0);page.addView(top,tp);
        LinearLayout legend=row();legend.setGravity(Gravity.CENTER_VERTICAL);
        legend.addView(dot(CYAN),new LinearLayout.LayoutParams(dp(5),dp(5)));legend.addView(label("拿",10,MUTED,false),lp(-2,-2,6,0,12,0));
        legend.addView(dot(PURPLE),new LinearLayout.LayoutParams(dp(5),dp(5)));legend.addView(label("退",10,MUTED,false),lp(-2,-2,6,0,0,0));
        FrameLayout.LayoutParams lg=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.START);lg.setMargins(dp(22),0,0,dp(14));page.addView(legend,lg);
        nextStop=button("",12);nextStop.setPadding(dp(16),0,dp(16),0);nextStop.setBackground(shape(RAISED,14,LINE));
        nextStop.setOnClickListener(v->{String code=map.nextCode();if(code!=null)showStall(code);});
        FrameLayout.LayoutParams np=new FrameLayout.LayoutParams(-2,dp(44),Gravity.BOTTOM|Gravity.END);np.setMargins(0,0,dp(18),dp(14));page.addView(nextStop,np);
        return page;
    }
    private LinearLayout buildForm(){
        LinearLayout page=column();page.setBackgroundColor(BG);
        LinearLayout toolbar=row();toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setPadding(dp(16),dp(14),dp(16),dp(12));
        LinearLayout segment=row();segment.setPadding(dp(3),dp(3),dp(3),dp(3));segment.setBackground(shape(SURFACE,14,LINE));
        String[] names={"全部","拿货","退货"};
        for(int i=0;i<3;i++){final int value=i;filters[i]=button(names[i],12);filters[i].setOnClickListener(v->{filter=value;renderForm();});segment.addView(filters[i],new LinearLayout.LayoutParams(0,dp(40),1));}
        toolbar.addView(segment,new LinearLayout.LayoutParams(0,-2,1));
        TextView add=button("＋退货",12);add.setTextColor(PURPLE);add.setBackground(shape(alpha(PURPLE,18),14,alpha(PURPLE,70)));add.setOnClickListener(v->addReturn());
        toolbar.addView(add,lp(dp(76),dp(46),10,0,0,0));page.addView(toolbar);
        ScrollView scroll=scroll();formList=column();formList.setPadding(dp(16),0,dp(16),dp(20));scroll.addView(formList);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));return page;
    }
    private ScrollView buildSettings(){
        ScrollView page=scroll();page.setBackgroundColor(BG);settingsList=column();settingsList.setPadding(dp(20),dp(24),dp(20),dp(28));page.addView(settingsList);return page;
    }
    private View buildTabs(){
        LinearLayout tabs=row();tabs.setPadding(dp(12),dp(5),dp(12),dp(5));tabs.setBackgroundColor(SURFACE);
        String[] names={"导航","表单","设置"};NavIconView.Kind[] kinds={NavIconView.Kind.MAP,NavIconView.Kind.FORM,NavIconView.Kind.SETTINGS};
        for(int i=0;i<3;i++){
            final int tab=i;LinearLayout item=column();item.setGravity(Gravity.CENTER);item.setFocusable(true);item.setContentDescription(names[i]);item.setOnClickListener(v->showTab(tab));
            NavIconView icon=new NavIconView(this);icon.setKind(kinds[i]);item.addView(icon,new LinearLayout.LayoutParams(dp(23),dp(23)));
            TextView text=label(names[i],10,MUTED,false);text.setGravity(Gravity.CENTER);item.addView(text,lp(-2,-2,0,4,0,0));
            tabs.addView(item,new LinearLayout.LayoutParams(0,-1,1));tabItems.add(item);tabIcons.add(icon);tabLabels.add(text);
        }return tabs;
    }
    private void showTab(int tab){
        currentTab=tab;for(int i=0;i<pages.size();i++){
            boolean selected=i==tab;pages.get(i).setVisibility(selected?View.VISIBLE:View.GONE);
            tabItems.get(i).setBackground(selected?shape(alpha(CYAN,14),14,Color.TRANSPARENT):null);
            tabIcons.get(i).setIconColor(selected?CYAN:MUTED);tabLabels.get(i).setTextColor(selected?CYAN:MUTED);
        }
        if(tab==0)refreshNavigation();else if(tab==1)renderForm();else renderSettings();
    }
    private void setFloor(int value){floor=value;preferences.edit().putInt("floor_v04",value).apply();refreshNavigation();}
    private void refreshNavigation(){
        map.setState(floor,sync.cursorX(floor),sync.cursorY(floor),sync.hasCursor(floor));
        for(int i=0;i<3;i++){
            boolean active=i+1==floor;floors[i].setTextColor(active?BG:MUTED);floors[i].setBackground(shape(active?CYAN:Color.TRANSPARENT,11,Color.TRANSPARENT));
            long pending=DataStore.pendingQuantityForFloor(i+1);floorBadges[i].setText(Long.toString(pending));floorBadges[i].setVisibility(pending>0?View.VISIBLE:View.GONE);
            floors[i].setContentDescription(String.format(Locale.CHINA,"%s，待办%d件",i==2?"其他":(i+1)+"F",pending));floors[i].setSelected(active);
        }
        updateNavigationStatus();
    }
    private void updateNavigationStatus(){
        if(nextStop==null||mapCount==null)return;
        mapCount.setText(map.pendingStalls()+" 个待办");
        String next=map.nextCode();nextStop.setText(next==null?"本层暂无待办":"最近档口  "+StallCode.parseAny(next).display()+"  ›");
        nextStop.setTextColor(next==null?MUTED:CYAN);nextStop.setEnabled(next!=null);
    }
    private void refreshAll(){refreshNavigation();renderForm();renderSettings();renderSheet();}
    private void renderForm(){
        if(formList==null)return;formList.removeAllViews();
        for(int i=0;i<3;i++){boolean active=filter==i;filters[i].setTextColor(active?TEXT:MUTED);filters[i].setBackground(shape(active?RAISED:Color.TRANSPARENT,11,Color.TRANSPARENT));}
        int count=0;
        for(DataStore.StallGroup group:DataStore.groupedTasks()){
            List<DataStore.MergedLine> lines=new ArrayList<>();for(DataStore.MergedLine line:group.lines())if(filter==0||(filter==1&&line.type==DataStore.TaskType.PICKUP)||(filter==2&&line.type==DataStore.TaskType.RETURN))lines.add(line);
            if(lines.isEmpty())continue;count++;formList.addView(stallContent(group,lines,false),lp(-1,-2,0,0,0,12));
        }
        if(count==0){TextView empty=label("暂无清单",14,MUTED,false);empty.setGravity(Gravity.CENTER);formList.addView(empty,lp(-1,dp(200),0,0,0,0));}
    }
    private View stallContent(DataStore.StallGroup group,List<DataStore.MergedLine> lines,boolean inSheet){
        LinearLayout card=column();if(!inSheet)card.setBackground(shape(SURFACE,18,LINE));
        LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(16),dp(16),dp(12),dp(12));
        LinearLayout name=column();TextView code=label(group.parsed.display(),20,TEXT,true);code.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));name.addView(code);
        name.addView(label(group.parsed.location(),10,MUTED,false),lp(-2,-2,0,4,0,0));header.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        if(group.totalPickupQuantity()>0)header.addView(label("拿 "+group.totalPickupQuantity(),11,CYAN,true),lp(-2,-2,0,0,9,0));
        if(group.totalReturnCount()>0)header.addView(label("退 "+group.totalReturnCount(),11,PURPLE,true),lp(-2,-2,0,0,9,0));
        TextView done=button(group.allDone()?"✓":"完成",12);done.setTextColor(group.allDone()?BG:CYAN);done.setBackground(shape(group.allDone()?CYAN:RAISED,12,group.allDone()?CYAN:LINE));done.setContentDescription(group.allDone()?"取消完成档口":"完成档口");
        done.setOnClickListener(v->{boolean target=!group.allDone();for(DataStore.Task task:group.items)task.done=target;taskChanged();});
        header.addView(done,new LinearLayout.LayoutParams(dp(48),dp(44)));card.addView(header);
        card.addView(amounts(group.items),lp(-1,-2,16,0,16,8));
        for(DataStore.MergedLine line:lines){card.addView(divider(),lp(-1,dp(1),16,0,16,0));card.addView(taskRow(line));}
        return card;
    }
    private View amounts(List<DataStore.Task> tasks){
        DataStore.Totals totals=DataStore.totals(tasks);long[] values={totals.pickupCents,totals.returnCents,totals.payableCents()};String[] names={"拿货金额","退货金额","应付金额"};
        LinearLayout grid=row();grid.setPadding(0,dp(10),0,dp(10));
        for(int i=0;i<3;i++){
            LinearLayout col=column();col.addView(label(names[i],10,MUTED,false));
            int color=i==2?(values[i]<0?PURPLE:CYAN):TEXT;TextView value=label(DataStore.formatMoney(values[i]),16,color,true);value.setMaxLines(1);
            if(Build.VERSION.SDK_INT>=26)value.setAutoSizeTextTypeUniformWithConfiguration(10,16,1,android.util.TypedValue.COMPLEX_UNIT_SP);
            col.addView(value,lp(-1,-2,0,7,0,0));grid.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        }return grid;
    }
    private View taskRow(DataStore.MergedLine line){
        LinearLayout row=row();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(14),dp(10),dp(8),dp(10));row.setAlpha(line.allDone()?.48f:1);
        int color=line.type==DataStore.TaskType.PICKUP?CYAN:PURPLE;
        TextView badge=button(line.type==DataStore.TaskType.PICKUP?"拿":"退",10);badge.setTextColor(color);badge.setBackground(shape(alpha(color,22),7,Color.TRANSPARENT));row.addView(badge,new LinearLayout.LayoutParams(dp(26),dp(26)));
        LinearLayout product=column();TextView title=label(line.product,13,TEXT,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);if(line.allDone())title.setPaintFlags(title.getPaintFlags()|Paint.STRIKE_THRU_TEXT_FLAG);product.addView(title);
        String subtitle=line.priceLabel();if(line.pendingUpload())subtitle+=" · 待提交";if(line.completedQuantity()>0&&!line.allDone())subtitle+=" · 已完成 "+line.completedQuantity();
        product.addView(label(subtitle,10,MUTED,false),lp(-1,-2,0,5,0,0));product.setOnClickListener(v->lineDetails(line));
        row.addView(product,weighted(1,10,0,6,0));
        LinearLayout numbers=column();numbers.setGravity(Gravity.END);
        TextView quantity=label("× "+line.quantity(),20,color,true);quantity.setMaxLines(1);quantity.setContentDescription("数量 "+line.quantity()+" 件");numbers.addView(quantity,new LinearLayout.LayoutParams(-2,-2));
        TextView amount=label(DataStore.formatMoney(line.amountCents()),11,MUTED,false);amount.setMaxLines(1);numbers.addView(amount,lp(-2,-2,0,3,0,0));row.addView(numbers,lp(-2,-2,2,0,0,0));
        CheckBox check=new CheckBox(this);check.setPadding(0,0,0,0);check.setGravity(Gravity.CENTER);check.setButtonTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{CYAN,MUTED}));
        check.setChecked(line.allDone());check.setContentDescription(line.product+(line.allDone()?" 取消完成":" 标记完成"));
        check.setOnCheckedChangeListener((b,checked)->{line.setDone(checked);taskChanged();});
        row.addView(check,lp(dp(44),dp(44),6,0,0,0));return row;
    }
    private void taskChanged(){sync.save();refreshAll();}
    private void lineDetails(DataStore.MergedLine line){
        StringBuilder message=new StringBuilder();for(DataStore.Task task:line.sources)message.append(task.done?"✓  ":"○  ").append(DataStore.formatMoney(task.unitPriceCents)).append(" × ").append(task.quantity).append("  =  ").append(DataStore.formatMoney((long)task.unitPriceCents*task.quantity)).append("\n");
        showMessage(line.product,message.toString());
    }
    private void showStall(String code){
        if(sheet!=null)sheet.dismiss();sheetCode=code;Dialog displayed=new Dialog(this);sheet=displayed;
        LinearLayout root=column();root.setPadding(dp(8),dp(8),dp(8),dp(16));root.setBackground(shape(SURFACE,24,LINE));
        LinearLayout handle=row();handle.setGravity(Gravity.CENTER);View bar=new View(this);bar.setBackground(shape(LINE,2,Color.TRANSPARENT));handle.addView(bar,new LinearLayout.LayoutParams(dp(34),dp(4)));root.addView(handle,new LinearLayout.LayoutParams(-1,dp(16)));
        TextView close=button("收起  ⌄",11);close.setTextColor(MUTED);close.setOnClickListener(v->displayed.dismiss());root.addView(close,new LinearLayout.LayoutParams(-1,dp(32)));
        ScrollView scroll=scroll();sheetBody=column();scroll.addView(sheetBody);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));displayed.setContentView(root);
        displayed.setOnDismissListener(d->{if(sheet==displayed){sheet=null;sheetCode=null;sheetBody=null;}});displayed.show();
        Window w=displayed.getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.setGravity(Gravity.BOTTOM);DataStore.StallGroup group=DataStore.findGroup(code);w.setLayout(-1,Math.min(dp(212+(group==null?0:group.lines().size()*72)),(int)(getResources().getDisplayMetrics().heightPixels*.68)));w.setDimAmount(.30f);}
        renderSheet();
    }
    private void renderSheet(){if(sheetBody==null||sheetCode==null)return;DataStore.StallGroup group=DataStore.findGroup(sheetCode);sheetBody.removeAllViews();if(group!=null)sheetBody.addView(stallContent(group,group.lines(),true));}
    private void renderSettings(){
        if(settingsList==null)return;settingsList.removeAllViews();settingsList.addView(label("设置",26,TEXT,true),lp(-1,-2,0,0,0,28));
        settingsList.addView(label("数据",11,MUTED,true),lp(-1,-2,2,0,0,12));
        LinearLayout data=column();data.setBackground(shape(SURFACE,18,LINE));
        String updated=sync.lastUpdated()==0?"手动获取所选视图的清单":"上次更新 "+new SimpleDateFormat("MM-dd HH:mm",Locale.CHINA).format(new Date(sync.lastUpdated()));
        data.addView(settingsRow(NavIconView.Kind.REFRESH,"刷新数据",updated,CYAN,()->runSync(false)));data.addView(divider(),lp(-1,dp(1),52,0,16,0));
        data.addView(settingsRow(NavIconView.Kind.UPLOAD,"提交退货",sync.pendingCount()==0?"没有待提交退货":sync.pendingCount()+" 条退货待提交",PURPLE,()->runSync(true)));settingsList.addView(data);
        settingsList.addView(label("连接",11,MUTED,true),lp(-1,-2,2,28,0,12));
        LinearLayout connections=column();connections.setBackground(shape(SURFACE,18,LINE));
        connections.addView(settingsRow(NavIconView.Kind.TABLE,"飞书直连",sync.sourceTitle(),CYAN,this::sourceConfiguration));settingsList.addView(connections);
        settingsList.addView(label(sync.isConfigured()?"手机直接连接飞书 · 仅手动更新":"填写表格链接、App ID 和 App Secret 即可连接",11,MUTED,false),lp(-1,-2,4,14,4,0));
        settingsList.addView(label("帮助与版本",11,MUTED,true),lp(-1,-2,2,28,0,12));
        LinearLayout about=column();about.setBackground(shape(SURFACE,18,LINE));
        about.addView(settingsRow(NavIconView.Kind.FORM,"飞书配置教程","权限、应用发布、添加文档应用与故障排查",CYAN,this::showSetupGuide));
        about.addView(divider(),lp(-1,dp(1),52,0,16,0));
        about.addView(settingsRow(NavIconView.Kind.REFRESH,"检查更新","当前 v"+BuildConfig.VERSION_NAME+" · GitHub 官方发布",CYAN,this::checkForUpdate));
        about.addView(divider(),lp(-1,dp(1),52,0,16,0));
        about.addView(settingsRow(NavIconView.Kind.TABLE,"开源项目","源码、问题反馈与最新安装包",MUTED,()->openWeb(ReleaseClient.REPOSITORY)));settingsList.addView(about);
    }
    private void checkForUpdate(){
        network("检查最新版本",()->new ReleaseClient().check(BuildConfig.VERSION_NAME),(result,error)->{
            if(error!=null){openDialog(new AlertDialog.Builder(this).setTitle("暂时无法检查更新").setMessage(error).setNegativeButton("关闭",null).setPositiveButton("打开发布页",(d,w)->openWeb(ReleaseClient.LATEST)).create());return;}
            boolean newer=result.optBoolean("newer");String version=result.optString("version");
            String message=newer?"当前 v"+BuildConfig.VERSION_NAME+"，可更新至 "+version+"。\n\n下载APK后由系统确认安装，同签名覆盖更新保留本机数据。\n\n"+result.optString("notes"):"当前 v"+BuildConfig.VERSION_NAME+" 已是最新版本。";
            AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle(newer?"发现新版本":"已是最新版本").setMessage(message).setNegativeButton("关闭",null);
            if(newer)dialog.setPositiveButton("下载新版",(d,w)->openWeb(result.optString("download")));else dialog.setPositiveButton("发布页",(d,w)->openWeb(ReleaseClient.LATEST));openDialog(dialog.create());
        });
    }
    private void openWeb(String url){
        try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(android.content.ActivityNotFoundException e){showMessage("无法打开链接","手机没有可用浏览器。请在浏览器打开：\n"+url);}
    }
    private void showSetupGuide(){
        try{
            String guide;try(java.io.InputStream input=getAssets().open("feishu-setup.md");java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream()){byte[] bytes=new byte[4096];int n;while((n=input.read(bytes))!=-1)out.write(bytes,0,n);guide=out.toString("UTF-8");}
            ScrollView scroll=scroll();TextView text=label(guide,13,TEXT,false);text.setTextIsSelectable(true);text.setPadding(dp(20),dp(12),dp(20),dp(16));scroll.addView(text);
            openDialog(new AlertDialog.Builder(this).setTitle("飞书配置教程（离线可读）").setView(scroll).setNegativeButton("关闭",null).setPositiveButton("网页版",(d,w)->openWeb(ReleaseClient.GUIDE)).create());
        }catch(java.io.IOException e){showMessage("配置教程", "请打开项目页面查看 docs/飞书配置教程.md\n"+ReleaseClient.REPOSITORY);}
    }
    private void showFeishuProblem(String title,String message){
        openDialog(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setNegativeButton("关闭",null).setPositiveButton("配置教程",(d,w)->showSetupGuide()).create());
    }
    private View settingsRow(NavIconView.Kind kind,String title,String subtitle,int color,Runnable action){
        LinearLayout row=row();row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(16),dp(17),dp(16),dp(17));row.setMinimumHeight(dp(78));row.setOnClickListener(v->action.run());row.setFocusable(true);
        NavIconView icon=new NavIconView(this);icon.setKind(kind);icon.setIconColor(color);row.addView(icon,new LinearLayout.LayoutParams(dp(22),dp(22)));
        LinearLayout texts=column();texts.addView(label(title,14,TEXT,true));TextView detail=label(subtitle,11,MUTED,false);detail.setMaxLines(2);detail.setEllipsize(TextUtils.TruncateAt.END);texts.addView(detail,lp(-1,-2,0,6,0,0));row.addView(texts,weighted(1,14,0,8,0));
        row.addView(label("›",22,MUTED,false));return row;
    }
    private void sourceConfiguration(){
        LinearLayout fields=dialogFields();EditText link=input("粘贴飞书知识库或多维表格完整链接",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        link.setSingleLine(false);link.setMinLines(3);link.setMaxLines(5);link.setGravity(Gravity.TOP);link.setPadding(dp(12),dp(12),dp(12),dp(12));link.setText(sync.sourceUrl());
        fields.addView(label("表格链接",12,MUTED,false),lp(-1,-2,0,12,0,8));fields.addView(link,new LinearLayout.LayoutParams(-1,dp(106)));
        fields.addView(label("复制地址栏中包含 table 和 view 的链接",11,MUTED,false),lp(-1,-2,0,12,0,8));
        EditText appId=input("订单助手的 cli_…",InputType.TYPE_CLASS_TEXT),secret=input(sync.isConfigured()?"已加密保存，留空保持现有密钥":"订单助手的 App Secret",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        appId.setText(sync.appId());secret.setSaveEnabled(false);secret.setLongClickable(false);if(Build.VERSION.SDK_INT>=26)secret.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        addField(fields,"App ID",appId);addField(fields,"App Secret",secret);
        fields.addView(label("密钥仅加密保存在本机，不需要电脑服务",11,MUTED,false),lp(-1,-2,0,14,0,8));
        TextView help=button("查看权限与文档应用配置教程",12);help.setTextColor(CYAN);help.setOnClickListener(v->showSetupGuide());fields.addView(help,new LinearLayout.LayoutParams(-1,dp(44)));
        if(sync.pendingCount()>0)fields.addView(label("原表的 "+sync.pendingCount()+" 条待提交退货会单独保留",11,PURPLE,false));
        ScrollView form=scroll();form.addView(fields);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("飞书直连").setView(form).setNegativeButton("取消",null).setPositiveButton("验证并保存",null).create();openDialog(d);
        d.getButton(-1).setOnClickListener(v->{String url=link.getText().toString().trim();if(url.isEmpty()){link.setError("请粘贴链接");return;}
            String id=appId.getText().toString().trim(),credential;
            try{credential=sync.effectiveSecret(id,secret.getText().toString());}catch(Exception e){secret.setError(e.getMessage());return;}
            network("验证飞书连接",()->sync.check(id,credential,url),(result,error)->{
                if(error!=null){showFeishuProblem("配置未保存",error+"\n\n原配置与本机清单保留。");return;}
                try{sync.configure(result);secret.setText("");refreshAll();d.dismiss();runSync(false);}catch(Exception e){showMessage("配置未保存",FeishuClient.safeMessage(e));}
            });
        });
    }
    private void runSync(boolean submit){
        if(!sync.isConfigured()){sourceConfiguration();return;}
        JSONObject payload=sync.prepareRequest(submit);
        network(submit?"提交退货并刷新":"刷新清单",()->sync.exchange(payload),(result,error)->{
            if(error!=null){showFeishuProblem("未能更新",error+"\n本机清单与退货草稿已保留");return;}
            String message=sync.apply(result);refreshAll();
            if(!result.optBoolean("ok")||sync.pendingCount()>0&&submit)showFeishuProblem("同步结果",message);else toast(message);
        });
    }
    private interface Request {JSONObject run() throws Exception;}
    private interface Response {void result(JSONObject json,String error);}
    private void network(String message,Request request,Response response){
        if(busy)return;busy=true;LinearLayout content=row();content.setGravity(Gravity.CENTER_VERTICAL);content.setPadding(dp(24),dp(24),dp(24),dp(24));
        ProgressBar spinner=new ProgressBar(this);spinner.setIndeterminateTintList(ColorStateList.valueOf(CYAN));content.addView(spinner,new LinearLayout.LayoutParams(dp(28),dp(28)));content.addView(label(message+"…",14,TEXT,false),lp(-2,-2,16,0,0,0));
        AlertDialog progress=new AlertDialog.Builder(this).setView(content).setCancelable(false).create();openDialog(progress);
        new Thread(()->{JSONObject value=null;String error=null;try{value=request.run();}catch(Exception e){error=FeishuClient.safeMessage(e);if(error==null)error="连接失败，请稍后重试";}
            JSONObject result=value;String problem=error;runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;progress.dismiss();response.result(result,problem);});},"market-manual-request").start();
    }
    private void addReturn(){
        LinearLayout fields=dialogFields();EditText stall=input("20533 / 20328.1 / 1X01",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS),product=input("款号、颜色、尺码",InputType.TYPE_CLASS_TEXT);
        addField(fields,"档口号",stall);addField(fields,"商品信息",product);
        LinearLayout numbers=row(),priceCol=column(),qtyCol=column();EditText price=input("0.00",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL),qty=input("1",InputType.TYPE_CLASS_NUMBER);qty.setText("1");
        addField(priceCol,"退货单价",price);addField(qtyCol,"数量",qty);numbers.addView(priceCol,new LinearLayout.LayoutParams(0,-2,1.3f));numbers.addView(qtyCol,weighted(.8f,12,0,0,0));fields.addView(numbers);
        TextView total=label("退款金额  —",13,PURPLE,true);fields.addView(total,lp(-1,-2,0,18,0,4));
        TextWatcher watch=new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){try{long cents=new BigDecimal(price.getText().toString()).movePointRight(2).longValueExact();int n=Integer.parseInt(qty.getText().toString());total.setText("退款金额  "+DataStore.formatMoney(Math.multiplyExact(cents,n)));}catch(Exception e){total.setText("退款金额  —");}}public void afterTextChanged(Editable e){}};price.addTextChangedListener(watch);qty.addTextChangedListener(watch);
        ScrollView scroll=scroll();scroll.addView(fields);
        AlertDialog d=new AlertDialog.Builder(this).setTitle("新增退货").setView(scroll).setNegativeButton("取消",null).setPositiveButton("保存退货",null).create();openDialog(d);
        d.getButton(-1).setOnClickListener(v->{
            String code=stall.getText().toString().trim(),name=product.getText().toString().trim();if(!DataStore.isUsableStallCode(code)){stall.setError("档口号不能为空、不能含控制字符且最多80字");return;}if(name.isEmpty()||name.length()>160){product.setError("请填写商品信息（最多160字）");return;}
            try{int cents=new BigDecimal(price.getText().toString().trim()).movePointRight(2).intValueExact(),quantity=Integer.parseInt(qty.getText().toString().trim());if(cents<=0||quantity<1||quantity>1000000)throw new IllegalArgumentException();
                DataStore.addManualReturn(code,name,cents,quantity);sync.save();filter=2;refreshAll();d.dismiss();toast("退货已保存，待手动提交");
            }catch(IllegalArgumentException|ArithmeticException e){price.setError("请检查单价和数量");}
        });
    }
    private void openDialog(AlertDialog d){d.show();if(d.getWindow()!=null){d.getWindow().setBackgroundDrawable(shape(SURFACE,20,LINE));d.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}if(d.getButton(-1)!=null)d.getButton(-1).setTextColor(CYAN);if(d.getButton(-2)!=null)d.getButton(-2).setTextColor(MUTED);}
    private void showMessage(String title,String message){openDialog(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("确定",null).create());}
    private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    private LinearLayout dialogFields(){LinearLayout fields=column();fields.setPadding(dp(22),0,dp(22),dp(14));return fields;}
    private void addField(LinearLayout fields,String name,EditText input){fields.addView(label(name,12,MUTED,false),lp(-1,-2,0,14,0,8));fields.addView(input,new LinearLayout.LayoutParams(-1,dp(48)));}
    private EditText input(String hint,int type){EditText e=new EditText(this);e.setTextSize(13);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setSingleLine(true);e.setInputType(type);e.setHint(hint);e.setPadding(dp(12),0,dp(12),0);e.setBackground(shape(BG,12,LINE));return e;}
    private ScrollView scroll(){ScrollView s=new ScrollView(this);s.setFillViewport(true);s.setClipToPadding(false);s.setVerticalScrollBarEnabled(false);return s;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);return v;}
    private TextView label(String value,float size,int color,boolean bold){TextView v=new TextView(this);v.setText(value);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);v.setGravity(Gravity.CENTER_VERTICAL);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return v;}
    private TextView button(String value,float size){TextView b=label(value,size,TEXT,true);b.setGravity(Gravity.CENTER);b.setFocusable(true);b.setMinimumHeight(dp(44));return b;}
    private View divider(){View v=new View(this);v.setBackgroundColor(LINE);return v;}
    private View dot(int color){View v=new View(this);v.setBackground(shape(color,4,Color.TRANSPARENT));return v;}
    private GradientDrawable shape(int fill,float radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(fill);d.setCornerRadius(dp(radius));if(stroke!=Color.TRANSPARENT)d.setStroke(dp(1),stroke);return d;}
    private LinearLayout.LayoutParams lp(int w,int h,float l,float t,float r,float b){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.setMargins(dp(l),dp(t),dp(r),dp(b));return p;}
    private LinearLayout.LayoutParams weighted(float weight,float l,float t,float r,float b){LinearLayout.LayoutParams p=lp(0,-2,l,t,r,b);p.weight=weight;return p;}
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
