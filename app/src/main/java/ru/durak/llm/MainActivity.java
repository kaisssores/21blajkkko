package ru.durak.llm;
import android.app.Activity;
import android.os.Bundle;
import android.widget.*;
public class MainActivity extends Activity {
    Model model; volatile int run=0;
    public void onCreate(Bundle b){
        super.onCreate(b);
        LinearLayout v=new LinearLayout(this);v.setOrientation(1);v.setPadding(32,32,32,32);v.setFitsSystemWindows(true);
        EditText in=new EditText(this);in.setHint("Напиши дурачку...");in.setText("Привет, ");
        TextView lab=new TextView(this);lab.setText("Безумие: слева зацикливается, справа несёт чушь");
        SeekBar bar=new SeekBar(this);bar.setMax(150);bar.setProgress(0);
        TextView lab2=new TextView(this);lab2.setText("Тупость: залипания и прыжки в мат, код, цифры");
        SeekBar dumb=new SeekBar(this);dumb.setMax(100);dumb.setProgress(40);
        Button go=new Button(this);go.setText("Загрузка...");go.setEnabled(false);
        Button stop=new Button(this);stop.setText("Стоп");
        TextView out=new TextView(this);out.setTextSize(18);out.setTextIsSelectable(true);
        ScrollView sc=new ScrollView(this);sc.addView(out);
        v.addView(in);v.addView(lab);v.addView(bar);v.addView(lab2);v.addView(dumb);v.addView(go);v.addView(stop);v.addView(sc);
        setContentView(v);
        Object lock=new Object();
        new Thread(()->{try{model=new Model(getAssets().open("model.bin"));
            runOnUiThread(()->{go.setText("Нести чушь");go.setEnabled(true);});
        }catch(Exception e){runOnUiThread(()->out.setText(e.toString()));}}).start();
        stop.setOnClickListener(x->run++);
        go.setOnClickListener(x->{
            int id=++run;String p=in.getText().toString();float t=bar.getProgress()/100f,d=dumb.getProgress()/100f;out.setText(p);
            new Thread(()->{synchronized(lock){
                if(id!=run)return;
                model.generate(p,500,t,d,c->{runOnUiThread(()->{if(id==run)out.append(String.valueOf(c));});return id==run;});
            }}).start();
        });
    }
    protected void onDestroy(){run++;super.onDestroy();}
}
