package ru.durak.llm;
import java.io.*;
import java.util.Random;
public class Model {
    static final int D=512,L=10,H=8,HD=64,FF=1888,C=256;
    public final char[] chars; final float[][] e,p; final float[] n;
    final float[][] n1=new float[L][],n2=new float[L][]; final M[][] w=new M[L][4];
    final float[][][] K=new float[L][C][D],V=new float[L][C][D];
    int pos=0; final Random rnd=new Random();
    static class M { int r,c; float[] s; byte[] q; }
    static float[] floats(DataInputStream in,int k)throws IOException{float[] a=new float[k];for(int i=0;i<k;i++)a[i]=in.readFloat();return a;}
    static M mat(DataInputStream in,int r,int c)throws IOException{
        M m=new M(); m.r=r;m.c=c;m.s=floats(in,r);m.q=new byte[r*c];
        byte[] b=new byte[r*c/2]; in.readFully(b);
        for(int i=0;i<b.length;i++){m.q[2*i]=(byte)((b[i]&15)-8);m.q[2*i+1]=(byte)(((b[i]>>4)&15)-8);}
        return m;
    }
    public Model(InputStream s)throws IOException{
        DataInputStream in=new DataInputStream(new BufferedInputStream(s,1<<16));
        chars=new char[in.readInt()]; for(int i=0;i<chars.length;i++)chars[i]=in.readChar();
        e=new float[chars.length][]; for(int i=0;i<e.length;i++)e[i]=floats(in,D);
        p=new float[C][]; for(int i=0;i<C;i++)p[i]=floats(in,D);
        n=floats(in,D);
        for(int l=0;l<L;l++){n1[l]=floats(in,D);n2[l]=floats(in,D);
            w[l][0]=mat(in,3*D,D);w[l][1]=mat(in,D,D);w[l][2]=mat(in,FF,D);w[l][3]=mat(in,D,FF);}
    }
    static float[] mul(M m,float[] x){
        float[] y=new float[m.r];
        for(int r=0;r<m.r;r++){
            int o=r*m.c; float a=0,b=0,c=0,d=0;
            for(int j=0;j<m.c;j+=4){a+=m.q[o+j]*x[j];b+=m.q[o+j+1]*x[j+1];c+=m.q[o+j+2]*x[j+2];d+=m.q[o+j+3]*x[j+3];}
            y[r]=(a+b+c+d)*m.s[r];
        }
        return y;
    }
    static float[] rms(float[] x,float[] g){
        float s=0;for(float v:x)s+=v*v; float k=(float)(1/Math.sqrt(s/x.length+1e-6));
        float[] y=new float[x.length];for(int i=0;i<x.length;i++)y[i]=x[i]*k*g[i];return y;
    }
    public void reset(){pos=0;}
    public float[] step(int tok){
        float[] x=new float[D]; for(int i=0;i<D;i++)x[i]=e[tok][i]+p[pos][i];
        for(int l=0;l<L;l++){
            float[] qkv=mul(w[l][0],rms(x,n1[l]));
            System.arraycopy(qkv,D,K[l][pos],0,D); System.arraycopy(qkv,2*D,V[l][pos],0,D);
            float[] att=new float[D];
            for(int h=0;h<H;h++){
                float[] sc=new float[pos+1]; float max=-1e30f,sum=0;
                for(int t=0;t<=pos;t++){float s=0;for(int i=h*HD;i<(h+1)*HD;i++)s+=qkv[i]*K[l][t][i];sc[t]=s/8;max=Math.max(max,sc[t]);}
                for(int t=0;t<=pos;t++){sc[t]=(float)Math.exp(sc[t]-max);sum+=sc[t];}
                for(int t=0;t<=pos;t++){float a=sc[t]/sum;for(int i=h*HD;i<(h+1)*HD;i++)att[i]+=a*V[l][t][i];}
            }
            float[] o=mul(w[l][1],att); for(int i=0;i<D;i++)x[i]+=o[i];
            float[] f=mul(w[l][2],rms(x,n2[l])); for(int i=0;i<FF;i++)if(f[i]<0)f[i]=0;
            float[] g=mul(w[l][3],f); for(int i=0;i<D;i++)x[i]+=g[i];
        }
        pos++;
        float[] h=rms(x,n), out=new float[chars.length];
        for(int c=0;c<out.length;c++){float s=0;for(int i=0;i<D;i++)s+=h[i]*e[c][i];out[c]=s;}
        return out;
    }
    public int sample(float[] z,float temp){
        int best=0;for(int i=1;i<z.length;i++)if(z[i]>z[best])best=i;
        if(temp<0.05f)return best;
        double[] pr=new double[z.length];double sum=0;
        for(int i=0;i<z.length;i++){pr[i]=Math.exp((z[i]-z[best])/temp);sum+=pr[i];}
        double r=rnd.nextDouble()*sum;
        for(int i=0;i<z.length;i++){r-=pr[i];if(r<=0)return i;}
        return best;
    }
    public interface Out{boolean put(char c);}
    public void generate(String prompt,int count,float temp,float dumb,Out out){
        String map=new String(chars); StringBuilder all=new StringBuilder("\n"+prompt);
        if(all.length()>200)all.delete(0,all.length()-200);
        reset(); float[] z=null;
        for(int i=0;i<all.length();i++)z=step(Math.max(0,map.indexOf(all.charAt(i))));
        StringBuilder forced=new StringBuilder();
        String[] jumps={"\nбля, ","\ndef ","\n0x","\n    return "," сука ","\n42 * "};
        for(int k=0;k<count;k++){
            if(forced.length()==0&&all.length()>20&&rnd.nextFloat()<dumb*0.04f){
                if(rnd.nextInt(3)>0){String tail=all.substring(all.length()-3-rnd.nextInt(12));for(int r=2+rnd.nextInt(5);r>0;r--)forced.append(tail);}
                else forced.append(jumps[rnd.nextInt(jumps.length)]);
            }
            int t;
            if(forced.length()>0){t=Math.max(0,map.indexOf(forced.charAt(0)));forced.deleteCharAt(0);}
            else t=sample(z,temp); all.append(chars[t]);
            if(!out.put(chars[t]))return;
            if(pos<C)z=step(t);
            else{reset();for(int i=all.length()-128;i<all.length();i++)z=step(Math.max(0,map.indexOf(all.charAt(i))));}
        }
    }
}
