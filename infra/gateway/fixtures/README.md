# Road provider contract fixture

`osrm-road.json` retains route distance, duration, geometry, legs and snapped waypoints from the public OSRM demo response fetched on 2026-12-11 UTC:

`https://router.project-osrm.org/route/v1/driving/106.750000,10.830000;106.820000,10.950000?alternatives=3&overview=full&geometries=geojson&radiuses=100;100&steps=true`

The fixture returns one 28,357 metre route with 794 geometry points. Attribution: OSRM routing engine and © OpenStreetMap contributors (ODbL, https://www.openstreetmap.org/copyright). Test locations are synthetic depot coordinates.

The isolated HTTP replay exercises the actual OSRM adapter and dispatch path reproducibly. It does not validate live road conditions, truck restrictions, traffic, traveled GPS distance, fuel consumption or carbon accuracy. Routing still rejects the application’s mock provider for an official dispatch. Never configure this replay server as a production provider.
