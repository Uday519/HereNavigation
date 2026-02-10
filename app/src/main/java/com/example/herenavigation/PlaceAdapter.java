package com.example.herenavigation;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.TextView;
import com.here.sdk.search.Place;
import java.util.List;

public class PlaceAdapter extends ArrayAdapter<Place> {

    public PlaceAdapter(Context context, List<Place> places) {
        super(context, 0, places);
    }

    @Override
    public View getView(int position, View convertView, ViewGroup parent) {
        Place place = getItem(position);

        if (convertView == null) {
            convertView = LayoutInflater.from(getContext()).inflate(
                    R.layout.suggestion_item, parent, false);
        }

        TextView suggestionTitle = convertView.findViewById(R.id.suggestionTitle);
        TextView suggestionAddress = convertView.findViewById(R.id.suggestionAddress);

        if (place != null) {
            suggestionTitle.setText(place.getTitle());

            String address = "";
            if (place.getAddress() != null && place.getAddress().addressText != null) {
                address = place.getAddress().addressText;
            }
            suggestionAddress.setText(address);
        }

        return convertView;
    }
}