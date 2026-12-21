-- Schema of the Dev Services database for the tests: the production schema as pg_dump wrote it (PostgreSQL 17,
-- PostGIS 3.6), without owners, grants, comments, psql-only commands and the statistics extension.
-- The entities and native queries name most tables without a schema, so the last statement puts schema symphony on
-- the database's search path.

CREATE EXTENSION IF NOT EXISTS postgis;

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

CREATE SCHEMA symphony;

CREATE EXTENSION IF NOT EXISTS postgis WITH SCHEMA public;

CREATE FUNCTION symphony.invalid_polygon(polygon text, expected_matches integer) RETURNS boolean
    LANGUAGE plpgsql
    AS $$
DECLARE
  cnt integer;
BEGIN
	cnt := 0;
	select count(distinct carea_id) into cnt
		from symphony.calculationarea,symphony.capolygon
		where cap_carea_id = carea_id
		and carea_default
		and ST_Intersects(ST_GeomFromGeoJSON(cap_polygon), ST_GeomFromGeoJSON(polygon))
		and ST_Area(ST_Intersection(ST_GeomFromGeoJSON(cap_polygon), ST_GeomFromGeoJSON(polygon)), false) > 0.1;

RETURN (cnt > expected_matches) ;
END; $$;

SET default_tablespace = '';

SET default_table_access_method = heap;

CREATE TABLE symphony.areatype (
    atype_id integer NOT NULL,
    atype_name text,
    atype_coastalarea boolean DEFAULT false NOT NULL
);

ALTER TABLE symphony.areatype ALTER COLUMN atype_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.areatype_atype_id_seq
    START WITH 421
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.atype_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.baselineversion (
    bver_id integer NOT NULL,
    bver_name text NOT NULL,
    bver_desc text,
    bver_validfrom date NOT NULL,
    bver_ecofilepath text NOT NULL,
    bver_presfilepath text NOT NULL,
    bver_locale character varying(10) DEFAULT 'sv'::character varying NOT NULL,
    bver_title text
);

ALTER TABLE symphony.baselineversion ALTER COLUMN bver_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.baselineversion_bver_id_seq
    START WITH 4
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.batch_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

CREATE TABLE symphony.batchcalculation (
    batchcalc_id integer NOT NULL,
    owner character varying(255) NOT NULL,
    execution_id integer,
    entities integer[] NOT NULL,
    calculated integer[] DEFAULT ARRAY[]::integer[] NOT NULL,
    failed integer[] DEFAULT ARRAY[]::integer[] NOT NULL,
    areas_calculation boolean DEFAULT false NOT NULL,
    areas_options json
);

ALTER TABLE symphony.batchcalculation ALTER COLUMN batchcalc_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.batchcalculation_batchcalc_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.bver_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.calcareasensmatrix (
    casen_id integer NOT NULL,
    casen_carea_id integer NOT NULL,
    casen_sensm_id integer,
    casen_comment text
);

ALTER TABLE symphony.calcareasensmatrix ALTER COLUMN casen_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.calcareasensmatrix_casen_id_seq
    START WITH 825
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.calculationarea (
    carea_id integer NOT NULL,
    carea_name text NOT NULL,
    carea_default boolean DEFAULT false NOT NULL,
    carea_default_sensm_id integer NOT NULL,
    carea_maxvalue double precision,
    carea_atype_id integer
);

ALTER TABLE symphony.calculationarea ALTER COLUMN carea_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.calculationarea_carea_id_seq
    START WITH 4039
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.calculationresult (
    cares_id integer NOT NULL,
    cares_baselinecalculation boolean NOT NULL,
    cares_calculationname character varying(255) NOT NULL,
    cares_impactmatrix double precision[] NOT NULL,
    cares_owner character varying(255) NOT NULL,
    cares_geotiff bytea,
    cares_timestamp timestamp without time zone NOT NULL,
    cares_bver_id integer NOT NULL,
    scenariosnapshot_id integer NOT NULL,
    cares_op character varying(255) DEFAULT 'CumulativeImpact'::character varying NOT NULL,
    cares_op_options json,
    cares_image bytea,
    cares_overflow uuid
);

ALTER TABLE symphony.calculationresult ALTER COLUMN cares_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.calculationresult_cares_id_seq
    START WITH 4002
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.scenariosnapshot (
    id integer NOT NULL,
    baselineid integer NOT NULL,
    changes json,
    ecosystems integer[] NOT NULL,
    name character varying(255) NOT NULL,
    normalization_type integer,
    normalization_userdefinedvalue double precision NOT NULL,
    owner character varying(255) NOT NULL,
    pressures integer[] NOT NULL,
    "timestamp" timestamp without time zone NOT NULL,
    normalization_stddevmultiplier double precision DEFAULT 0 NOT NULL,
    polygon json NOT NULL,
    areas json NOT NULL,
    normalization_value double precision[],
    area_matrix_map integer[] NOT NULL
);

CREATE VIEW symphony.calculationresultslice AS
 SELECT cr.cares_id AS id,
    cr.cares_bver_id AS baselineversion_id,
    cr.cares_calculationname AS calculationname,
    cr.cares_timestamp AS "timestamp",
    cr.cares_owner AS owner,
    (cr.cares_geotiff IS NULL) AS ispurged,
    (((((s.changes ->> 'baseChanges'::text))::json ->> 'PRESSURE'::text) IS NOT NULL) OR ((((s.changes ->> 'baseChanges'::text))::json ->> 'ECOSYSTEM'::text) IS NOT NULL) OR (( SELECT count(ac.key) AS count
           FROM json_each(((s.changes ->> 'areaChanges'::text))::json) ac(key, value)
          WHERE (NOT ((ac.value)::text = '{}'::text))) > 0)) AS haschanges
   FROM (symphony.scenariosnapshot s
     JOIN symphony.calculationresult cr ON ((cr.scenariosnapshot_id = s.id)));

CREATE SEQUENCE symphony.cap_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.capolygon (
    cap_id integer NOT NULL,
    cap_carea_id integer NOT NULL,
    cap_polygon text NOT NULL,
    pg_polygon public.geometry(MultiPolygon,4326)
);

ALTER TABLE symphony.capolygon ALTER COLUMN cap_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.capolygon_cap_id_seq
    START WITH 590
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.carea_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE SEQUENCE symphony.cares_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE SEQUENCE symphony.casen_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.compoundcomparison (
    id integer NOT NULL,
    baseline_id integer NOT NULL,
    cmp_name character varying(255) DEFAULT ''::character varying NOT NULL,
    cmp_calculations integer[] NOT NULL,
    cmp_result json NOT NULL,
    cmp_owner character varying(255) NOT NULL,
    cmp_timestamp timestamp without time zone NOT NULL
);

ALTER TABLE symphony.compoundcomparison ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.compoundcomparison_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.hibernate_sequence
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;

CREATE TABLE symphony.meta_bands (
    metaband_id integer NOT NULL,
    metaband_bver_id integer NOT NULL,
    metaband_category character varying(64) NOT NULL,
    metaband_number integer NOT NULL,
    metaband_default_selected boolean DEFAULT true NOT NULL
);

ALTER TABLE symphony.meta_bands ALTER COLUMN metaband_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.meta_bands_metaband_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.meta_values (
    metaval_id integer NOT NULL,
    metaval_band_id integer NOT NULL,
    metaval_language character varying(2) NOT NULL,
    metaval_field character varying(255) NOT NULL,
    metaval_value text NOT NULL
);

ALTER TABLE symphony.meta_values ALTER COLUMN metaval_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.meta_values_metaval_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.narea_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.nationalarea (
    narea_id integer NOT NULL,
    narea_countryiso3 text NOT NULL,
    narea_areas text,
    narea_type text,
    narea_types text
);

ALTER TABLE symphony.nationalarea ALTER COLUMN narea_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.nationalarea_narea_id_seq
    START WITH 115
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.reliabilitypartition (
    rp_id integer NOT NULL,
    rp_metaband_id integer NOT NULL,
    rp_value integer NOT NULL,
    rp_polygon public.geometry(MultiPolygon,4326)
);

ALTER TABLE symphony.reliabilitypartition ALTER COLUMN rp_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.reliabilitypartition_rp_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.scenario (
    id integer NOT NULL,
    baselineid integer NOT NULL,
    changes json,
    ecosystems integer[] NOT NULL,
    name character varying(255) NOT NULL,
    normalization_type integer,
    normalization_userdefinedvalue double precision NOT NULL,
    owner character varying(255) NOT NULL,
    pressures integer[] NOT NULL,
    "timestamp" timestamp without time zone NOT NULL,
    latestcalculation_cares_id integer,
    normalization_stddevmultiplier double precision DEFAULT 0 NOT NULL,
    operation smallint DEFAULT 0 NOT NULL,
    operation_options json
);

ALTER TABLE symphony.scenario ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.scenario_id_seq
    START WITH 1326
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.scenarioarea (
    id integer NOT NULL,
    changes json,
    feature json NOT NULL,
    matrix json,
    scenario integer NOT NULL,
    excluded_coastal integer,
    custom_calcarea integer,
    polygon public.geometry(MultiPolygon,4326)
);

ALTER TABLE symphony.scenarioarea ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.scenarioarea_id_seq
    START WITH 478
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

ALTER TABLE symphony.scenariosnapshot ALTER COLUMN id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.scenariosnapshot_id_seq
    START WITH 1327
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.sens_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.sensitivity (
    sens_id integer NOT NULL,
    sens_pres_band_id integer NOT NULL,
    sens_eco_band_id integer NOT NULL,
    sens_value numeric NOT NULL,
    sens_sensm_id integer NOT NULL
);

ALTER TABLE symphony.sensitivity ALTER COLUMN sens_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.sensitivity_sens_id_seq1
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.sensitivitymatrix (
    sensm_id integer NOT NULL,
    sensm_name text NOT NULL,
    sensm_bver_id integer NOT NULL,
    sensm_owner text
);

ALTER TABLE symphony.sensitivitymatrix ALTER COLUMN sensm_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.sensitivitymatrix_sensm_id_seq
    START WITH 225
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE SEQUENCE symphony.sensm_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE SEQUENCE symphony.susr_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE SEQUENCE symphony.sver_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE SEQUENCE symphony.uda_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    MAXVALUE 2147483647
    CACHE 1;

CREATE TABLE symphony.userdefarea (
    uda_id integer NOT NULL,
    uda_name text NOT NULL,
    uda_description text,
    uda_polygon text NOT NULL,
    uda_owner text NOT NULL
);

ALTER TABLE symphony.userdefarea ALTER COLUMN uda_id ADD GENERATED ALWAYS AS IDENTITY (
    SEQUENCE NAME symphony.userdefarea_uda_id_seq
    START WITH 2154
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1
);

CREATE TABLE symphony.usersettings (
    "user" character varying(255) NOT NULL,
    settings json DEFAULT '{}'::json NOT NULL
);

ALTER TABLE ONLY symphony.areatype
    ADD CONSTRAINT atype_name UNIQUE (atype_name);

ALTER TABLE ONLY symphony.areatype
    ADD CONSTRAINT atype_pk PRIMARY KEY (atype_id);

ALTER TABLE ONLY symphony.batchcalculation
    ADD CONSTRAINT batchcalculation_pkey PRIMARY KEY (batchcalc_id);

ALTER TABLE ONLY symphony.baselineversion
    ADD CONSTRAINT bver_name UNIQUE (bver_name);

ALTER TABLE ONLY symphony.baselineversion
    ADD CONSTRAINT bver_pk PRIMARY KEY (bver_id);

ALTER TABLE ONLY symphony.calculationresult
    ADD CONSTRAINT calculationresult_pkey PRIMARY KEY (cares_id);

ALTER TABLE ONLY symphony.capolygon
    ADD CONSTRAINT cap_pk PRIMARY KEY (cap_id);

ALTER TABLE ONLY symphony.calculationarea
    ADD CONSTRAINT carea_pk PRIMARY KEY (carea_id);

ALTER TABLE ONLY symphony.calcareasensmatrix
    ADD CONSTRAINT casen_pk PRIMARY KEY (casen_id);

ALTER TABLE ONLY symphony.compoundcomparison
    ADD CONSTRAINT comparisondata_pkey PRIMARY KEY (id);

ALTER TABLE ONLY symphony.meta_bands
    ADD CONSTRAINT metaband_pk PRIMARY KEY (metaband_id);

ALTER TABLE ONLY symphony.meta_bands
    ADD CONSTRAINT metaband_uq UNIQUE (metaband_bver_id, metaband_category, metaband_number);

ALTER TABLE ONLY symphony.meta_values
    ADD CONSTRAINT metaval_pk PRIMARY KEY (metaval_id);

ALTER TABLE ONLY symphony.meta_values
    ADD CONSTRAINT metavalue_uq UNIQUE (metaval_band_id, metaval_language, metaval_field);

ALTER TABLE ONLY symphony.nationalarea
    ADD CONSTRAINT narea_pk PRIMARY KEY (narea_id);

ALTER TABLE ONLY symphony.scenario
    ADD CONSTRAINT scenario_pkey PRIMARY KEY (id);

ALTER TABLE ONLY symphony.scenarioarea
    ADD CONSTRAINT scenarioarea_pkey PRIMARY KEY (id);

ALTER TABLE ONLY symphony.scenariosnapshot
    ADD CONSTRAINT scenariosnapshot_pkey PRIMARY KEY (id);

ALTER TABLE ONLY symphony.sensitivity
    ADD CONSTRAINT sensitivity_pkey PRIMARY KEY (sens_id);

ALTER TABLE ONLY symphony.sensitivitymatrix
    ADD CONSTRAINT sensm_pk PRIMARY KEY (sensm_id);

ALTER TABLE ONLY symphony.userdefarea
    ADD CONSTRAINT uda_pk PRIMARY KEY (uda_id);

ALTER TABLE ONLY symphony.reliabilitypartition
    ADD CONSTRAINT uncertaintyextent_pkey PRIMARY KEY (rp_id);

ALTER TABLE ONLY symphony.usersettings
    ADD CONSTRAINT usersettings_pkey PRIMARY KEY ("user");

CREATE INDEX calc_sens_fk_inx ON symphony.calculationarea USING btree (carea_default_sensm_id);

CREATE INDEX caplygon_gix1 ON symphony.capolygon USING gist (public.st_geomfromgeojson(cap_polygon));

CREATE INDEX carea_atype_fk_inx ON symphony.calculationarea USING btree (carea_atype_id);

CREATE INDEX casen_carea_fk_inx ON symphony.calcareasensmatrix USING btree (casen_carea_id);

CREATE INDEX casen_sensm_fk_inx ON symphony.calcareasensmatrix USING btree (casen_sensm_id);

CREATE INDEX fki_fk_scenario_cares_id ON symphony.scenario USING btree (latestcalculation_cares_id);

CREATE INDEX sensm_bver_fk_inx ON symphony.sensitivitymatrix USING btree (sensm_bver_id);

ALTER TABLE ONLY symphony.capolygon
    ADD CONSTRAINT cap_carea_fk FOREIGN KEY (cap_carea_id) REFERENCES symphony.calculationarea(carea_id);

ALTER TABLE ONLY symphony.calculationarea
    ADD CONSTRAINT carea_atype_fk FOREIGN KEY (carea_atype_id) REFERENCES symphony.areatype(atype_id);

ALTER TABLE ONLY symphony.calculationarea
    ADD CONSTRAINT carea_default_sensm_fk FOREIGN KEY (carea_default_sensm_id) REFERENCES symphony.sensitivitymatrix(sensm_id);

ALTER TABLE ONLY symphony.calcareasensmatrix
    ADD CONSTRAINT casen_carea_fk FOREIGN KEY (casen_carea_id) REFERENCES symphony.calculationarea(carea_id);

ALTER TABLE ONLY symphony.calcareasensmatrix
    ADD CONSTRAINT casen_sensm_fk FOREIGN KEY (casen_sensm_id) REFERENCES symphony.sensitivitymatrix(sensm_id);

ALTER TABLE ONLY symphony.calculationresult
    ADD CONSTRAINT fk246cnbonhi3ghxfshgf5191rv FOREIGN KEY (scenariosnapshot_id) REFERENCES symphony.scenariosnapshot(id);

ALTER TABLE ONLY symphony.compoundcomparison
    ADD CONSTRAINT fk_cmpdata_baseline FOREIGN KEY (baseline_id) REFERENCES symphony.baselineversion(bver_id) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY symphony.reliabilitypartition
    ADD CONSTRAINT fk_rp_band_id FOREIGN KEY (rp_metaband_id) REFERENCES symphony.meta_bands(metaband_id);

ALTER TABLE ONLY symphony.scenario
    ADD CONSTRAINT fk_scenario_cares_id FOREIGN KEY (latestcalculation_cares_id) REFERENCES symphony.calculationresult(cares_id) ON UPDATE CASCADE ON DELETE SET NULL;

ALTER TABLE ONLY symphony.scenarioarea
    ADD CONSTRAINT fk_scenarioarea_ca FOREIGN KEY (custom_calcarea) REFERENCES symphony.calculationarea(carea_id) ON UPDATE CASCADE ON DELETE SET NULL NOT VALID;

ALTER TABLE ONLY symphony.scenarioarea
    ADD CONSTRAINT fk_scenarioarea_scenario_id FOREIGN KEY (scenario) REFERENCES symphony.scenario(id) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY symphony.calculationresult
    ADD CONSTRAINT fkaovq8y0qo466b4o4cte6e4nl1 FOREIGN KEY (cares_bver_id) REFERENCES symphony.baselineversion(bver_id);

ALTER TABLE ONLY symphony.calculationresult
    ADD CONSTRAINT fkp8qk3cc9arpleknvxrm0rgrkl FOREIGN KEY (scenariosnapshot_id) REFERENCES symphony.scenariosnapshot(id);

ALTER TABLE ONLY symphony.meta_bands
    ADD CONSTRAINT metaband_bver_fk FOREIGN KEY (metaband_bver_id) REFERENCES symphony.baselineversion(bver_id) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY symphony.meta_values
    ADD CONSTRAINT metaval_band_fk FOREIGN KEY (metaval_band_id) REFERENCES symphony.meta_bands(metaband_id);

ALTER TABLE ONLY symphony.calculationresult
    ADD CONSTRAINT scenariosnapshot_fk FOREIGN KEY (scenariosnapshot_id) REFERENCES symphony.scenariosnapshot(id) ON UPDATE CASCADE ON DELETE CASCADE NOT VALID;

ALTER TABLE ONLY symphony.sensitivity
    ADD CONSTRAINT sens_eco_band_fk FOREIGN KEY (sens_eco_band_id) REFERENCES symphony.meta_bands(metaband_id) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY symphony.sensitivity
    ADD CONSTRAINT sens_pres_band_fk FOREIGN KEY (sens_pres_band_id) REFERENCES symphony.meta_bands(metaband_id) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY symphony.sensitivity
    ADD CONSTRAINT sens_sensm_fk FOREIGN KEY (sens_sensm_id) REFERENCES symphony.sensitivitymatrix(sensm_id) ON UPDATE CASCADE ON DELETE CASCADE;

ALTER TABLE ONLY symphony.sensitivitymatrix
    ADD CONSTRAINT sensm_bver_fk FOREIGN KEY (sensm_bver_id) REFERENCES symphony.baselineversion(bver_id);

ALTER DATABASE symphony SET search_path TO symphony, public;
