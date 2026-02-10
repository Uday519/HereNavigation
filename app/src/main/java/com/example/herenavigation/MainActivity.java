package com.example.herenavigation;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.here.sdk.core.*;
import com.here.sdk.core.engine.*;
import com.here.sdk.core.errors.InstantiationErrorException;
import com.here.sdk.mapview.*;
import com.here.sdk.routing.*;
import com.here.sdk.search.*;
import java.util.*;

public class MainActivity extends AppCompatActivity {
    private MapView mapView;
    private SearchEngine searchEngine;
    private RoutingEngine routingEngine;

    private EditText fromSearchBox;
    private EditText toSearchBox;
    private ListView suggestionsListView;
    private TextView loadingText;
    private ProgressBar fromSearchProgress;
    private ProgressBar toSearchProgress;
    private View progressOverlay;
    private TextView progressText;
    private Button clearFromBtn;
    private Button clearToBtn;
    private Button routeBtn;
    private LinearLayout routeInfoPanel;
    private TextView routeDistance;
    private TextView routeDuration;
    private Button clearRouteBtn;

    private List<Place> currentPlaces = new ArrayList<>();
    private PlaceAdapter placeAdapter;

    private GeoCoordinates fromLocation;
    private GeoCoordinates toLocation;
    private boolean isSearchingFrom = true; // Track which field is active

    // Track markers and polylines
    private MapMarker fromMarker;
    private MapMarker toMarker;
    private List<MapPolyline> mapPolylines = new ArrayList<>();

    private Handler searchHandler = new Handler(Looper.getMainLooper());
    private Runnable searchRunnable;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Initialize SDK BEFORE setContentView
        initializeHERESDK();
        setContentView(R.layout.activity_main);

        mapView = findViewById(R.id.map_view);
        mapView.onCreate(savedInstanceState);

        initEngines();
        loadMap();
        setupUI();
    }

    private void initializeHERESDK() {
        AuthenticationMode auth = AuthenticationMode.withKeySecret(
                BuildConfig.HERE_ACCESS_KEY_ID,
                BuildConfig.HERE_ACCESS_KEY_SECRET);
        SDKOptions options = new SDKOptions(auth);
        try {
            SDKNativeEngine.makeSharedInstance(this, options);
            Log.d("HERE", "HERE SDK initialized successfully");
        } catch (InstantiationErrorException e) {
            Log.e("HERE", "SDK initialization failed: " + e.error.name());
            throw new RuntimeException("HERE SDK init failed: " + e.error.name());
        }
    }

    private void initEngines() {
        try {
            searchEngine = new SearchEngine();
            routingEngine = new RoutingEngine();
            Log.d("HERE", "Engines initialized successfully");
        } catch (InstantiationErrorException e) {
            Log.e("HERE", "Engine init failed: " + e.getMessage());
            throw new RuntimeException("Engine init failed");
        }
    }

    private void loadMap() {
        mapView.getMapScene().loadScene(MapScheme.NORMAL_DAY, error -> {
            if (error == null) {
                mapView.getCamera().lookAt(
                        new GeoCoordinates(19.0760, 72.8777),
                        new MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, 10000)
                );
                Log.d("HERE", "Map loaded successfully");
            } else {
                Log.e("HERE", "Map load error: " + error.name());
                Toast.makeText(this, "Map load failed", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void setupUI() {
        fromSearchBox = findViewById(R.id.fromSearchBox);
        toSearchBox = findViewById(R.id.toSearchBox);
        suggestionsListView = findViewById(R.id.suggestionsListView);
        loadingText = findViewById(R.id.loadingText);
        fromSearchProgress = findViewById(R.id.fromSearchProgress);
        toSearchProgress = findViewById(R.id.toSearchProgress);
        progressOverlay = findViewById(R.id.progressOverlay);
        progressText = findViewById(R.id.progressText);
        clearFromBtn = findViewById(R.id.clearFromBtn);
        clearToBtn = findViewById(R.id.clearToBtn);
        routeBtn = findViewById(R.id.routeBtn);
        routeInfoPanel = findViewById(R.id.routeInfoPanel);
        routeDistance = findViewById(R.id.routeDistance);
        routeDuration = findViewById(R.id.routeDuration);
        clearRouteBtn = findViewById(R.id.clearRouteBtn);

        // Setup adapter
        placeAdapter = new PlaceAdapter(this, currentPlaces);
        suggestionsListView.setAdapter(placeAdapter);

        // FROM search box listeners
        fromSearchBox.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                isSearchingFrom = true;
            }
        });

        fromSearchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (searchRunnable != null) {
                    searchHandler.removeCallbacks(searchRunnable);
                }

                clearFromBtn.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);

                if (s.length() == 0) {
                    hideSuggestions();
                    fromLocation = null;
                    removeFromMarker();
                    updateRouteButton();
                    return;
                }

                isSearchingFrom = true;
                searchRunnable = () -> searchPlaces(s.toString());
                searchHandler.postDelayed(searchRunnable, 300);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // TO search box listeners
        toSearchBox.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) {
                isSearchingFrom = false;
            }
        });

        toSearchBox.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (searchRunnable != null) {
                    searchHandler.removeCallbacks(searchRunnable);
                }

                clearToBtn.setVisibility(s.length() > 0 ? View.VISIBLE : View.GONE);

                if (s.length() == 0) {
                    hideSuggestions();
                    toLocation = null;
                    removeToMarker();
                    updateRouteButton();
                    return;
                }

                isSearchingFrom = false;
                searchRunnable = () -> searchPlaces(s.toString());
                searchHandler.postDelayed(searchRunnable, 300);
            }

            @Override
            public void afterTextChanged(Editable s) {}
        });

        // Click on suggestion
        suggestionsListView.setOnItemClickListener((parent, view, position, id) -> {
            Place selectedPlace = currentPlaces.get(position);
            selectPlace(selectedPlace);
        });

        // Clear buttons
        clearFromBtn.setOnClickListener(v -> {
            fromSearchBox.setText("");
            fromLocation = null;
            removeFromMarker();
            updateRouteButton();
        });

        clearToBtn.setOnClickListener(v -> {
            toSearchBox.setText("");
            toLocation = null;
            removeToMarker();
            updateRouteButton();
        });

        // Route button
        routeBtn.setOnClickListener(v -> calculateRoute());

        // Clear route button
        clearRouteBtn.setOnClickListener(v -> clearRoute());
    }

    private void searchPlaces(String queryString) {
        if (queryString == null || queryString.trim().isEmpty()) {
            return;
        }

        showSearchProgress();

        SearchOptions searchOptions = new SearchOptions();
        searchOptions.languageCode = LanguageCode.EN_US;
        searchOptions.maxItems = 10;

        GeoCoordinates currentPosition = mapView.getCamera().getState().targetCoordinates;
        GeoCircle searchCircle = new GeoCircle(currentPosition, 50000);

        TextQuery.Area queryArea = new TextQuery.Area(searchCircle);
        TextQuery query = new TextQuery(queryString, queryArea);

        searchEngine.searchByText(query, searchOptions, (searchError, places) -> {
            runOnUiThread(() -> {
                hideSearchProgress();

                if (searchError != null) {
                    Log.e("HERE", "Search failed: " + searchError.toString());
                    showError("Search failed. Please try again.");
                    return;
                }

                if (places == null || places.isEmpty()) {
                    Log.d("HERE", "No results found for: " + queryString);
                    showNoResults();
                    return;
                }

                Log.d("HERE", "Found " + places.size() + " places");
                showSuggestions(places);
            });
        });
    }

    private void selectPlace(Place place) {
        if (place != null && place.getGeoCoordinates() != null) {
            GeoCoordinates coords = place.getGeoCoordinates();
            String title = place.getTitle();

            if (isSearchingFrom) {
                fromLocation = coords;
                fromSearchBox.setText(title);
                fromSearchBox.setSelection(title.length());
                addFromMarker(coords, title);
            } else {
                toLocation = coords;
                toSearchBox.setText(title);
                toSearchBox.setSelection(title.length());
                addToMarker(coords, title);
            }

            // Move camera to selected location
            mapView.getCamera().lookAt(coords, new MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, 1000));

            hideSuggestions();
            updateRouteButton();
            Toast.makeText(this, "Selected: " + title, Toast.LENGTH_SHORT).show();
        }
    }

    private void addFromMarker(GeoCoordinates coordinates, String title) {
        removeFromMarker();

        try {
            MapImage mapImage = MapImageFactory.fromResource(getResources(), android.R.drawable.ic_menu_mylocation);
            fromMarker = new MapMarker(coordinates, mapImage);

            Metadata metadata = new Metadata();
            metadata.setString("title", title);
            metadata.setString("type", "from");
            fromMarker.setMetadata(metadata);

            mapView.getMapScene().addMapMarker(fromMarker);
            Log.d("HERE", "Added FROM marker at: " + coordinates.latitude + ", " + coordinates.longitude);
        } catch (Exception e) {
            Log.e("HERE", "Error adding FROM marker: " + e.getMessage());
        }
    }

    private void addToMarker(GeoCoordinates coordinates, String title) {
        removeToMarker();

        try {
            MapImage mapImage = MapImageFactory.fromResource(getResources(), android.R.drawable.ic_menu_mylocation);
            toMarker = new MapMarker(coordinates, mapImage);

            Metadata metadata = new Metadata();
            metadata.setString("title", title);
            metadata.setString("type", "to");
            toMarker.setMetadata(metadata);

            mapView.getMapScene().addMapMarker(toMarker);
            Log.d("HERE", "Added TO marker at: " + coordinates.latitude + ", " + coordinates.longitude);
        } catch (Exception e) {
            Log.e("HERE", "Error adding TO marker: " + e.getMessage());
        }
    }

    private void removeFromMarker() {
        if (fromMarker != null) {
            mapView.getMapScene().removeMapMarker(fromMarker);
            fromMarker = null;
        }
    }

    private void removeToMarker() {
        if (toMarker != null) {
            mapView.getMapScene().removeMapMarker(toMarker);
            toMarker = null;
        }
    }

    private void clearPolylines() {
        for (MapPolyline polyline : mapPolylines) {
            mapView.getMapScene().removeMapPolyline(polyline);
        }
        mapPolylines.clear();
    }

    private void updateRouteButton() {
        boolean canCalculateRoute = (fromLocation != null && toLocation != null);
        routeBtn.setEnabled(canCalculateRoute);
        routeBtn.setAlpha(canCalculateRoute ? 1.0f : 0.5f);
    }

    private void calculateRoute() {
        if (fromLocation == null || toLocation == null) {
            Toast.makeText(this, "Please select both FROM and TO locations", Toast.LENGTH_SHORT).show();
            return;
        }

        showProgress("Calculating route...");

        Waypoint startWaypoint = new Waypoint(fromLocation);
        Waypoint destinationWaypoint = new Waypoint(toLocation);
        List<Waypoint> waypoints = new ArrayList<>(Arrays.asList(startWaypoint, destinationWaypoint));

        routingEngine.calculateRoute(waypoints, new CarOptions(), (routingError, routes) -> {
            runOnUiThread(() -> {
                hideProgress();

                if (routingError != null) {
                    Log.e("HERE", "Routing error: " + routingError);
                    showError("Could not calculate route");
                    return;
                }

                if (routes == null || routes.isEmpty()) {
                    showError("No route found");
                    return;
                }

                Route route = routes.get(0);
                displayRoute(route);

                int lengthInMeters = route.getLengthInMeters();
                int durationInSeconds = Math.toIntExact(route.getDuration().getSeconds());

                // Update route info panel
                String distanceText = lengthInMeters < 1000 ?
                        "Distance: " + lengthInMeters + " m" :
                        String.format("Distance: %.1f km", lengthInMeters / 1000.0);
                routeDistance.setText(distanceText);

                String durationText = durationInSeconds < 3600 ?
                        "Duration: " + (durationInSeconds / 60) + " min" :
                        String.format("Duration: %d h %d min", durationInSeconds / 3600, (durationInSeconds % 3600) / 60);
                routeDuration.setText(durationText);

                routeInfoPanel.setVisibility(View.VISIBLE);

                Toast.makeText(this, "Route calculated successfully", Toast.LENGTH_SHORT).show();
                Log.d("HERE", "Route: " + distanceText + ", " + durationText);
            });
        });
    }

    private void displayRoute(Route route) {
        clearPolylines();

        GeoPolyline geoPolyline = route.getGeometry();
        MapPolyline.SolidRepresentation representation;
        try {
            representation = new MapPolyline.SolidRepresentation(
                    new MapMeasureDependentRenderSize(RenderSize.Unit.PIXELS, 8),
                    Color.valueOf(0, 0.56f, 0.93f, 0.9f),
                    LineCap.ROUND
            );
        } catch (MapPolyline.Representation.InstantiationException |
                 MapMeasureDependentRenderSize.InstantiationException e) {
            throw new RuntimeException(e);
        }

        MapPolyline mapPolyline = new MapPolyline(geoPolyline, representation);
        mapView.getMapScene().addMapPolyline(mapPolyline);
        mapPolylines.add(mapPolyline);

        // Fit camera to show entire route
        fitCameraToRoute(geoPolyline);
    }

    private void fitCameraToRoute(GeoPolyline geoPolyline) {
        if (geoPolyline.vertices.isEmpty()) return;

        // Get start and end points
        GeoCoordinates start = geoPolyline.vertices.get(0);
        GeoCoordinates end = geoPolyline.vertices.get(geoPolyline.vertices.size() - 1);

        // Calculate center
        double centerLat = (start.latitude + end.latitude) / 2.0;
        double centerLon = (start.longitude + end.longitude) / 2.0;
        GeoCoordinates center = new GeoCoordinates(centerLat, centerLon);

        // Calculate distance between start and end
        double latDiff = Math.abs(start.latitude - end.latitude);
        double lonDiff = Math.abs(start.longitude - end.longitude);
        double distance = Math.sqrt(latDiff * latDiff + lonDiff * lonDiff) * 111320 * 1.5; // meters with padding

        mapView.getCamera().lookAt(center, new MapMeasure(MapMeasure.Kind.DISTANCE_IN_METERS, distance));
    }

    private void clearRoute() {
        clearPolylines();
        routeInfoPanel.setVisibility(View.GONE);
        Toast.makeText(this, "Route cleared", Toast.LENGTH_SHORT).show();
    }

    private void showSuggestions(List<Place> places) {
        currentPlaces.clear();
        currentPlaces.addAll(places);
        placeAdapter.notifyDataSetChanged();
        suggestionsListView.setVisibility(View.VISIBLE);
        loadingText.setVisibility(View.GONE);
    }

    private void hideSuggestions() {
        suggestionsListView.setVisibility(View.GONE);
        loadingText.setVisibility(View.GONE);
    }

    private void showNoResults() {
        currentPlaces.clear();
        placeAdapter.notifyDataSetChanged();
        loadingText.setText("No results found");
        loadingText.setVisibility(View.VISIBLE);
        suggestionsListView.setVisibility(View.GONE);
    }

    private void showSearchProgress() {
        if (isSearchingFrom) {
            fromSearchProgress.setVisibility(View.VISIBLE);
        } else {
            toSearchProgress.setVisibility(View.VISIBLE);
        }
        loadingText.setText("Searching...");
        loadingText.setVisibility(View.VISIBLE);
        suggestionsListView.setVisibility(View.GONE);
    }

    private void hideSearchProgress() {
        fromSearchProgress.setVisibility(View.GONE);
        toSearchProgress.setVisibility(View.GONE);
    }

    private void showProgress(String message) {
        progressText.setText(message);
        progressOverlay.setVisibility(View.VISIBLE);
    }

    private void hideProgress() {
        progressOverlay.setVisibility(View.GONE);
    }

    private void showError(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    @Override
    protected void onPause() {
        mapView.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        mapView.onResume();
        super.onResume();
    }

    @Override
    protected void onDestroy() {
        removeFromMarker();
        removeToMarker();
        clearPolylines();
        mapView.onDestroy();
        SDKNativeEngine engine = SDKNativeEngine.getSharedInstance();
        if (engine != null) {
            engine.dispose();
            SDKNativeEngine.setSharedInstance(null);
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        mapView.onSaveInstanceState(outState);
        super.onSaveInstanceState(outState);
    }
}