package com.marketflow.picking;

import android.content.Context;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;

/** Key material is non-exportable; the app stores only authenticated ciphertext in preferences. */
final class SecretStore {
    private static final String ALIAS="market_feishu_config_v05";
    private final android.content.SharedPreferences preferences;
    SecretStore(Context c){preferences=c.getSharedPreferences("market_secrets",Context.MODE_PRIVATE);}
    private SecretKey key() throws GeneralSecurityException,java.io.IOException {
        KeyStore store=KeyStore.getInstance("AndroidKeyStore");store.load(null);
        if(!store.containsAlias(ALIAS)){
            KeyGenerator generator=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
            generator.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());generator.generateKey();
        }
        return (SecretKey)store.getKey(ALIAS,null);
    }
    boolean exists(){return preferences.contains("config");}
    String read(){
        String value=preferences.getString("config","");if(value.isEmpty())return "";
        try{String[] parts=value.split(":",2);Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,key(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));
            return new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),java.nio.charset.StandardCharsets.UTF_8);
        }catch(Exception e){throw new IllegalStateException("本机飞书凭据无法解密，请重新配置连接");}
    }
    void write(String value){
        try{Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,key());
            String sealed=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)),Base64.NO_WRAP);
            if(!preferences.edit().putString("config",sealed).commit())throw new IllegalStateException();
        }catch(Exception e){throw new IllegalStateException("无法安全保存飞书凭据，原配置未更改");}
    }
}
