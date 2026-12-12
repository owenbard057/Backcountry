# Elevation data attribution

The mountain range templates in `ranges/` and `ranges19/`, the Red Canyon Country templates in `canyons/`,
and the regional templates in `regional21/` are
derived from the open **Terrain Tiles** dataset
(Mapzen/Tilezen terrarium tiles hosted on the AWS Registry of Open Data,
https://registry.opendata.aws/terrain-tiles/). Each template is a heavily reduced derivative:
a ~100–240 m grid of normalised, reshaped relief around one range, not the original elevations.
They were built with `TopoTemplateBuilder` (developer tool, not shipped in the jar). The regional crops
use signed, linearly resampled Terrarium heights. See `regional21/*/index.txt` for the included places
and `regional21/SHA256SUMS` for the checked-in derived grids.

Required attribution for the underlying sources:

* ArcticDEM terrain data DEM(s) were created from DigitalGlobe, Inc., imagery and funded under
  National Science Foundation awards 1043681, 1559691, and 1542736;
* Australia terrain data © Commonwealth of Australia (Geoscience Australia) 2017;
* Austria terrain data © offene Daten Österreichs – Digitales Geländemodell (DGM) Österreich;
* Canada terrain data contains information licensed under the Open Government Licence – Canada;
* Europe terrain data produced using Copernicus data and information funded by the European
  Union - EU-DEM layers;
* Global ETOPO1 terrain data U.S. National Oceanic and Atmospheric Administration;
* Mexico terrain data source: INEGI, Continental relief, 2016;
* New Zealand terrain data Copyright 2011 Crown copyright (c) Land Information New Zealand and
  the New Zealand Government (All rights reserved);
* Norway terrain data © Kartverket;
* United Kingdom terrain data © Environment Agency copyright and/or database right 2015. All
  rights reserved;
* United States 3DEP (formerly NED) and global GMTED2010 and SRTM terrain data courtesy of the
  U.S. Geological Survey.

The ranges used are in the US (3DEP/SRTM, public domain), Alaska and Yukon (3DEP, ArcticDEM,
Canadian CDEM), Canada (CDEM), the Alps (EU-DEM/Copernicus), and the Himalaya, Karakoram and
Patagonia (SRTM, public domain). See `ranges/index.txt` for the list.

The Red Canyon Country places (canyons, butte fields and desert ranges in Arizona, Utah and
Nevada) are all in the United States: USGS 3DEP and SRTM, public domain. See `canyons/index.txt`.
