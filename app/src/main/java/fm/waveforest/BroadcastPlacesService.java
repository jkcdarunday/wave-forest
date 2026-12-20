package fm.waveforest;

import android.content.Intent;
import androidx.car.app.*;
import androidx.car.app.validation.HostValidator;

public final class BroadcastPlacesService extends CarAppService {
    @Override public HostValidator createHostValidator(){
        return new HostValidator.Builder(this)
            .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample).build();
    }
    @Override public Session onCreateSession(SessionInfo info){
        return new Session(){
            private BroadcastScreen globe;
            @Override public void onCarConfigurationChanged(android.content.res.Configuration configuration){
                if(globe!=null)globe.configurationChanged();
            }
            @Override public Screen onCreateScreen(Intent intent){
                globe=new BroadcastScreen(getCarContext());
                return globe;
            }
        };
    }
}
