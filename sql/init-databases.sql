-- Run against PostgreSQL 14 as a superuser (e.g. `psql -U postgres -f init-databases.sql`)
-- Creates the four databases used by CivicVote's microservices.
-- Tables are created or updated by Hibernate (ddl-auto=update) on service startup; existing data is retained.

CREATE DATABASE civicvote_auth;
CREATE DATABASE civicvote_election;
CREATE DATABASE civicvote_voting;
CREATE DATABASE civicvote_result;
