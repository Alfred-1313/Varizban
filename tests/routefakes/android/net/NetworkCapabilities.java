package android.net;
public final class NetworkCapabilities {
    public static final int NET_CAPABILITY_INTERNET=12;
    public boolean available=true;
    public boolean hasCapability(int n){return n==NET_CAPABILITY_INTERNET&&available;}
}
