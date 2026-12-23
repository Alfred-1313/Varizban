package ir.varizban.app;

import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

public final class UpdateProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    public String getType(Uri u){return XUpdate.uri().equals(u)?"application/vnd.android.package-archive":null;}
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        if(!"r".equals(mode)||getType(u)==null)throw new FileNotFoundException();
        return ParcelFileDescriptor.open(XUpdate.file(getContext()),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    public Cursor query(Uri u,String[] projection,String selection,String[] args,String order){
        if(getType(u)==null)return null;
        MatrixCursor rows=new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE});
        rows.addRow(new Object[]{"Varizban.apk",XUpdate.file(getContext()).length()});return rows;
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
