-- bluebird (1.52.1.10): flight slides in the TV ticker, set per location.
-- flights_enabled: show flights at all; flight_airport: IATA code for the departures/arrivals board
-- (needs the AERODATABOX_API_KEY secret); flight_radius_nm: how far out "overhead" flights are listed.
alter table public.sites
  add column if not exists flights_enabled boolean not null default true,
  add column if not exists flight_airport text,
  add column if not exists flight_radius_nm integer not null default 15;

alter table public.sites drop constraint if exists sites_flight_airport_iata;
alter table public.sites add constraint sites_flight_airport_iata
  check (flight_airport is null or flight_airport ~ '^[A-Z]{3}$');

alter table public.sites drop constraint if exists sites_flight_radius_range;
alter table public.sites add constraint sites_flight_radius_range
  check (flight_radius_nm between 3 and 50);
