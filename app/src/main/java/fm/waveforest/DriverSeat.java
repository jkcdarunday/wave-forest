package fm.waveforest;

import android.car.Car;
import android.car.VehicleAreaSeat;
import android.car.VehiclePropertyIds;
import android.car.hardware.property.CarPropertyManager;
import android.content.Context;

// Keep the optional Automotive classes out of the phone activity's signatures.
final class DriverSeat {
    static int read(Context context){
        Car car=Car.createCar(context);
        if(car==null)return 0;
        try{
            CarPropertyManager properties=(CarPropertyManager)car.getCarManager(Car.PROPERTY_SERVICE);
            if(properties==null)return 0;
            int seat=properties.getIntProperty(VehiclePropertyIds.INFO_DRIVER_SEAT,0);
            return switch(seat){
                case VehicleAreaSeat.SEAT_ROW_1_LEFT -> MainActivity.LEFT;
                case VehicleAreaSeat.SEAT_ROW_1_RIGHT -> MainActivity.RIGHT;
                default -> 0;
            };
        }finally{car.disconnect();}
    }
}
