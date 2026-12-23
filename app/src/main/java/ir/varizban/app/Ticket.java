package ir.varizban.app;

import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Ticket extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path paper=new Path(), check=new Path(),fold=new Path();
    Ticket(Context c){
        super(c);
        paper.moveTo(29,15);paper.lineTo(72,15);paper.lineTo(88,31);paper.lineTo(88,92);
        for(int i=88;i>=40;i-=10)paper.lineTo(i-5,87);
        paper.lineTo(27,92);paper.lineTo(21,87);paper.lineTo(21,23);paper.quadTo(21,15,29,15);
        paper.close();
        fold.moveTo(72,15);fold.lineTo(72,27);fold.quadTo(72,31,76,31);fold.lineTo(88,31);fold.close();
        check.moveTo(69,78);check.lineTo(76,85);check.lineTo(90,70);
        p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    }
    void dot(Canvas c,float x,float y,float r,int col){p.setColor(col);p.setStyle(Paint.Style.FILL);c.drawCircle(x,y,r,p);}
    void star(Canvas c,float x,float y,int s){
        p.setColor(Ui.MINT);p.setStrokeWidth(2.4f);
        c.drawLine(x-s,y,x+s,y,p);c.drawLine(x,y-s,x,y+s,p);
    }
    @Override protected void onDraw(Canvas c) {
        float s=Math.min(getWidth(),getHeight())/112f;
        c.translate((getWidth()-112*s)/2,(getHeight()-112*s)/2);c.scale(s,s);
        dot(c,55,56,52,0x15ffffff);dot(c,55,56,43,0x15ffffff);
        c.save();c.rotate(-12,55,53);p.setColor(0x390e0848);c.translate(-4,7);c.drawPath(paper,p);
        c.translate(4,-7);p.setColor(0xfffafaff);c.drawPath(paper,p);p.setColor(0xffc7bfff);c.drawPath(fold,p);
        p.setColor(0xff6a5be3);p.setStrokeWidth(5);c.drawLine(33,31,49,31,p);
        p.setColor(0xffc7bffd);p.setStrokeWidth(4);c.drawLine(33,45,75,45,p);c.drawLine(33,55,64,55,p);c.drawLine(33,65,48,65,p);
        c.restore();dot(c,80,78,23,0xff4639b5);dot(c,80,78,20,Ui.MINT);
        p.setColor(0xff056456);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);c.drawPath(check,p);
        star(c,90,16,5);star(c,13,74,4);dot(c,8,27,2.4f,0xfffddf82);dot(c,104,50,2,Ui.WHITE);
    }
}
