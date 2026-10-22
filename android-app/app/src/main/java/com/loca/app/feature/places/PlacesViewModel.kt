package com.loca.app.feature.places

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.loca.app.LocaApplication
import com.loca.app.data.model.Place
import com.loca.app.data.repository.PlaceRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PlacesUiState(
    val places: List<Place> = emptyList(),
    val isAddPlaceDialogOpen: Boolean = false,
    val editingPlace: Place? = null,
    val deletingPlace: Place? = null,
    val selectedPlaceForVisits: Place? = null,
    val placeVisits: List<com.loca.app.data.model.PlaceVisitItem> = emptyList(),
    val isLoading: Boolean = false,
    val isLoadingVisits: Boolean = false
)

class PlacesViewModel(
    private val placeRepository: PlaceRepository = LocaApplication.instance.placeRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PlacesUiState())
    val uiState: StateFlow<PlacesUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            placeRepository.places.collect { places ->
                _uiState.update { it.copy(places = places) }
            }
        }
        viewModelScope.launch {
            placeRepository.refreshPlaces()
        }
    }

    fun setAddPlaceDialogOpen(open: Boolean) {
        _uiState.update { it.copy(isAddPlaceDialogOpen = open) }
    }

    fun setEditingPlace(place: Place?) {
        _uiState.update { it.copy(editingPlace = place) }
    }

    fun setDeletingPlace(place: Place?) {
        _uiState.update { it.copy(deletingPlace = place) }
    }

    fun selectPlaceForVisits(place: Place?) {
        _uiState.update { it.copy(selectedPlaceForVisits = place, isLoadingVisits = place != null) }
        if (place != null) {
            viewModelScope.launch {
                val visits = placeRepository.getPlaceVisits(place.id)
                _uiState.update { it.copy(placeVisits = visits, isLoadingVisits = false) }
            }
        } else {
            _uiState.update { it.copy(placeVisits = emptyList(), isLoadingVisits = false) }
        }
    }

    fun addPlace(name: String, address: String, customLat: Double? = null, customLng: Double? = null, radius: Double = 100.0) {

        viewModelScope.launch {
            val curLoc = LocaApplication.instance.locationRepository.currentLocation.value
            val lat = customLat ?: curLoc?.latitude ?: 0.0
            val lng = customLng ?: curLoc?.longitude ?: 0.0
            placeRepository.addPlace(
                name = name,
                address = address.ifBlank { "Custom Destination" },
                lat = lat,
                lng = lng,
                radius = radius
            )
            _uiState.update { it.copy(isAddPlaceDialogOpen = false) }
        }
    }

    fun updatePlace(placeId: String, name: String, address: String, radius: Double, enabled: Boolean) {
        viewModelScope.launch {
            placeRepository.updatePlace(placeId, name, address, radius, enabled)
            _uiState.update { it.copy(editingPlace = null) }
        }
    }

    fun deletePlace(placeId: String) {
        viewModelScope.launch {
            placeRepository.deletePlace(placeId)
            _uiState.update { it.copy(deletingPlace = null) }
        }
    }

    fun toggleGeofence(placeId: String, enabled: Boolean) {
        viewModelScope.launch {
            placeRepository.toggleGeofence(placeId, enabled)
        }
    }
}

