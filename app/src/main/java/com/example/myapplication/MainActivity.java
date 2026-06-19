package com.example.myapplication;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;

public class MainActivity extends AppCompatActivity implements SensorEventListener, LocationListener {

    private static final int PERMISSION_REQUEST_CODE = 101;

    // Komponen UI Kamera
    private Button btnAmbilFoto;
    private ImageView ivHasilFoto;

    // Launcher baru untuk Kamera (menggantikan onActivityResult)
    private final ActivityResultLauncher<Intent> cameraLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    Bundle extras = result.getData().getExtras();
                    if (extras != null) {
                        Bitmap imageBitmap = (Bitmap) extras.get("data");
                        ivHasilFoto.setImageBitmap(imageBitmap);
                    }
                }
            }
    );

    // Komponen UI GPS
    private TextView tvStatusGps, tvLatitude, tvLongitude, tvAkurasi, tvAlamat;
    private LocationManager locationManager;

    // Komponen UI & Hardware Sensor Suhu
    private TextView tvSensorSuhu;
    private SensorManager sensorManager;
    private Sensor ambientTemperatureSensor;
    private boolean isTemperatureSensorAvailable;

    // Receiver untuk suhu baterai sebagai cadangan
    private final BroadcastReceiver batteryTempReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            if (!isTemperatureSensorAvailable) {
                int temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0);
                float celsius = temperature / 10f;
                tvSensorSuhu.setText("Suhu Perangkat (Baterai): " + celsius + " °C");
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // Inisialisasi Komponen UI
        btnAmbilFoto = findViewById(R.id.btn_ambil_foto);
        ivHasilFoto = findViewById(R.id.iv_hasil_foto);

        tvStatusGps = findViewById(R.id.tv_status_gps);
        tvLatitude = findViewById(R.id.tv_latitude);
        tvLongitude = findViewById(R.id.tv_longitude);
        tvAkurasi = findViewById(R.id.tv_akurasi);
        tvAlamat = findViewById(R.id.tv_alamat);

        tvSensorSuhu = findViewById(R.id.tv_sensor_suhu);

        // --- LOGIKA KAMERA ---
        btnAmbilFoto.setOnClickListener(v -> {
            Intent captureImage = new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            // resolveActivity tidak diperlukan untuk ACTION_IMAGE_CAPTURE jika kita pakai <queries> di manifest
            // tapi launcher akan menangani jika tidak ada app kamera
            try {
                cameraLauncher.launch(captureImage);
            } catch (Exception e) {
                Toast.makeText(MainActivity.this, "Tidak ada aplikasi kamera", Toast.LENGTH_SHORT).show();
            }
        });

        // --- LOGIKA SENSOR SUHU ---
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE) != null) {
            ambientTemperatureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_AMBIENT_TEMPERATURE);
            isTemperatureSensorAvailable = true;
        } else {
            isTemperatureSensorAvailable = false;
        }

        // --- MINTA RUNTIME PERMISSION (Otomatis saat start) ---
        checkAndRequestPermissions();
    }

    // --- LOGIKA GPS ---
    private void startGPS() {
        try {
            locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);

            boolean isGpsEnabled = locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER);
            boolean isNetworkEnabled = locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);

            if (!isGpsEnabled && !isNetworkEnabled) {
                tvStatusGps.setText("Layanan Lokasi nonaktif.");
                return;
            }

            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
                ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
                
                if (isNetworkEnabled) {
                    locationManager.requestLocationUpdates(LocationManager.NETWORK_PROVIDER, 5000, 5, this);
                }
                
                if (isGpsEnabled) {
                    locationManager.requestLocationUpdates(LocationManager.GPS_PROVIDER, 5000, 5, this);
                }

                tvStatusGps.setText("Mencari lokasi...");

                Location lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
                if (lastKnown == null) lastKnown = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
                if (lastKnown != null) {
                    onLocationChanged(lastKnown);
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    public void onLocationChanged(@NonNull Location location) {
        tvStatusGps.setText("Terhubung!");
        tvLatitude.setText(String.valueOf(location.getLatitude()));
        tvLongitude.setText(String.valueOf(location.getLongitude()));
        tvAkurasi.setText("Akurasi: " + location.getAccuracy() + "m");

        // Mendapatkan Nama Lokasi (Alamat)
        try {
            Geocoder geocoder = new Geocoder(this, Locale.getDefault());
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                // Versi Baru (Android 13+)
                geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1, addresses -> {
                    if (addresses != null && !addresses.isEmpty()) {
                        runOnUiThread(() -> tvAlamat.setText(addresses.get(0).getAddressLine(0)));
                    }
                });
            } else {
                // Versi Lama
                List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                if (addresses != null && !addresses.isEmpty()) {
                    tvAlamat.setText(addresses.get(0).getAddressLine(0));
                }
            }
        } catch (Exception e) {
            tvAlamat.setText("Gagal mendapatkan nama lokasi");
            e.printStackTrace();
        }
    }

    // --- SIKLUS HIDUP SENSOR & GPS ---
    @Override
    protected void onResume() {
        super.onResume();
        if (isTemperatureSensorAvailable) {
            sensorManager.registerListener(this, ambientTemperatureSensor, SensorManager.SENSOR_DELAY_NORMAL);
        } else {
            registerReceiver(batteryTempReceiver, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (isTemperatureSensorAvailable) {
            sensorManager.unregisterListener(this);
        } else {
            try {
                unregisterReceiver(batteryTempReceiver);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
        if (locationManager != null) {
            locationManager.removeUpdates(this);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_AMBIENT_TEMPERATURE) {
            float nilaiSuhu = event.values[0];
            tvSensorSuhu.setText(nilaiSuhu + " °C");
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}

    // Runtime Permission (Otomatis Popup saat aplikasi dibuka)
    private void checkAndRequestPermissions() {
        String[] permissions = {
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION,
                Manifest.permission.CAMERA
        };

        boolean allGranted = true;
        for (String permission : permissions) {
            if (ActivityCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                allGranted = false;
                break;
            }
        }

        if (!allGranted) {
            ActivityCompat.requestPermissions(this, permissions, PERMISSION_REQUEST_CODE);
        } else {
            startGPS();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            boolean locationGranted = false;
            for (int i = 0; i < permissions.length; i++) {
                if (permissions[i].equals(Manifest.permission.ACCESS_FINE_LOCATION) && grantResults[i] == PackageManager.PERMISSION_GRANTED) {
                    locationGranted = true;
                    break;
                }
            }
            if (locationGranted) startGPS();
        }
    }
}