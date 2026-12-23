package android.net;
public final class ConnectivityManager {
    public NetworkCapabilities network=new NetworkCapabilities();
    public NetworkCapabilities getNetworkCapabilities(Object active){return network;}
    public Object getActiveNetwork(){return network;}
}
