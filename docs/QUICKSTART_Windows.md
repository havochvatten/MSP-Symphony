# Local Development Setup Guide (Windows + WSL2)

- [Quick Daily Start (After Initial Setup)](#quick-daily-start-after-initial-setup)
- [Initial Setup](#initial-setup)
  - [1. Prerequisites](#1-prerequisites)
  - [2. Install and Configure WSL2 + Ubuntu](#2-install-and-configure-wsl2--ubuntu)
  - [3. Clone the MSP-Symphony Repository](#3-clone-the-msp-symphony-repository)
  - [4. PostgreSQL + PostGIS Setup (with Baseline Data)](#4-postgresql--postgis-setup)
    - [4.1 Start and Enable PostgreSQL](#41-start-and-enable-postgresql)
    - [4.2 Configure Authentication and connections](#42-configure-authentication-and-connections)
    - [4.3 Create Database User, Database and Enable PostGIS](#43-create-database-user-database-and-enable-postgis)
    - [4.4 Populate Database](#44-populate-database)
  - [5. Add Application User for Login](#5-add-application-user-for-login)
  - [6. Create and Populate Cache, Config and Data Directories](#6-create-and-populate-cache-config-and-data-directories)
    - [6.1 Cache directories](#61-cache-directories)
    - [6.2 Config directory](#62-config-directory)
    - [6.3 Data directory](#63-data-directory)
  - [7. Start the Backend](#7-start-the-backend)
  - [8. Frontend Setup](#8-frontend-setup)
- [Troubleshooting](#troubleshooting)
  - [PostgreSQL / Database](#postgresql--database)
  - [Backend](#backend)
  - [General](#general)

_Target_: Quarkus backend + PostgreSQL 16 + PostGIS + Angular frontend

## Quick Daily Start (After Initial Setup)

#### Terminal 1 – Postgresql

```sh
sudo service postgresql start
```

#### Terminal 2 - Backend

```sh
source ~/symphony-local/backend.env
cd ~/repos/MSP-Symphony/symphony-ws
mvn quarkus:dev -Dquarkus.datasource.db-version=16
```

Use your own PostgreSQL version, see [step 7](#7-start-the-backend).

#### Terminal 3 - Frontend

```sh
cd ~/repos/MSP-Symphony/frontend
PROXY_TARGET=local ng serve --ssl=false
```

Open browser → http://localhost:4200

## Initial Setup

### 1. Prerequisites

- Windows 10/11 with WSL2 enabled (wsl --install)
- At least 16 GB RAM (32 GB strongly recommended)
- Administrator rights on Windows

### 2. Install and Configure WSL2 + Ubuntu

In PowerShell (as Administrator):

```powershell
wsl --install
wsl --set-default-version 2
Open Ubuntu (terminal) and run:
sudo apt update && sudo apt upgrade -y
sudo apt install openjdk-21-jdk postgresql postgresql-contrib postgis
gdal-bin unzip wget curl git -y
```

The backend build requires Maven 3.9.9 or later (`version.maven.min` in `symphony-ws/pom.xml`), and the `maven`
package in Ubuntu is older (3.8.7 in 24.04, 3.6.3 in 22.04). Install Apache Maven from the Apache archive instead:

```sh
MAVEN_VERSION=3.9.11
wget -P /tmp https://archive.apache.org/dist/maven/maven-3/$MAVEN_VERSION/binaries/apache-maven-$MAVEN_VERSION-bin.tar.gz
sudo tar -xzf /tmp/apache-maven-$MAVEN_VERSION-bin.tar.gz -C /opt
sudo ln -sfn /opt/apache-maven-$MAVEN_VERSION /opt/maven
echo 'export PATH=/opt/maven/bin:$PATH' | sudo tee /etc/profile.d/maven.sh
source /etc/profile.d/maven.sh
mvn -version   # should print Apache Maven 3.9.x and Java version: 21
```

### 3. Clone the MSP-Symphony Repository

Create a dedicated folder for repositories (if you don't already have one):

```sh
mkdir -p ~/repos
```

Clone the repository:

```sh
cd ~/repos
git clone https://github.com/havochvatten/MSP-Symphony.git
```

The backend unit tests read their test data from a git submodule
(`symphony-ws/src/test/resources`). Starting the backend in step 7 does not run the tests, but to run them, fetch the
submodule once:

```sh
cd ~/repos/MSP-Symphony
git submodule update --init
```

(Optional) if you are using a fork, clone it instead:

```sh
git clone https://github.com/YOURUSERNAME/MSP-Symphony.git
```

## 4. PostgreSQL + PostGIS Setup

### 4.1 Start and Enable PostgreSQL

```sh
sudo systemctl enable --now postgresql
```

Then set a password:

```sh
sudo -u postgres psql
ALTER USER postgres WITH PASSWORD 'YourStrongPasswordHere!';
exit
```

### 4.2 Configure Authentication and connections

Edit the PostgreSQL authentication file (adjust version number if not 16):

```sh
sudo nano /etc/postgresql/16/main/pg_hba.conf
```

Replace or ensure the file contains the following related to postgres and symphony:
pg_hba.conf

```
# Database administrative login by Unix domain socket
local   all             postgres                                scram-sha-256

# Specific rule for the symphony application user (local socket)
local   symphony        symphony                                scram-sha-256

# "local" is for Unix domain socket connections only
local   all             all                                     peer

# Allow connections from Windows host (important for WSL)
host    all             all             0.0.0.0/0               scram-sha-256

# IPv4 local connections
host    all             all             127.0.0.1/32            scram-sha-256

# IPv6 local connections
host    all             all             ::1/128                 scram-sha-256

# Replication (default)
local   replication     all                                     peer
host    replication     all             127.0.0.1/32            scram-sha-256
host    replication     all             ::1/128                 scram-sha-256
```

Save and exit, then restart PostgreSQL:

```sh
sudo systemctl restart postgresql
```

### 4.3 Create Database User, Database and Enable PostGIS

```sh
sudo -u postgres psql << EOF
CREATE USER symphony WITH PASSWORD 'symphony';
CREATE DATABASE symphony OWNER symphony;
\c symphony
CREATE EXTENSION IF NOT EXISTS postgis;
GRANT ALL PRIVILEGES ON DATABASE symphony TO symphony;
GRANT ALL ON SCHEMA public TO symphony;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON TABLES TO symphony;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT ALL ON SEQUENCES TO symphony;
EOF
```

### 4.4 Populate Database

The database should be populated with a specific dataset referencing GeoTIFF data rasters, referred to as 'Baseline's or `BaselineVersion`s.
A "streamlined" instruction to accomplish this will be included here shortly.
[A separate tool](https://github.com/havochvatten/symphony-import) to facilitate this step is currently in development.

_( TODO! Write generic "quickstart" instruction utilizing [symphony-import-tool](https://github.com/havochvatten/symphony-import) )_

### 5. Add Application User for Login

For local development the backend reads its users from two text files. Create a directory for them outside the
repository, which only you can read:

```sh
mkdir -p ~/symphony-local
chmod 700 ~/symphony-local
```

Create the file with user names and passwords. The user name has to be in lower case, or the backend does not start:

```sh
nano ~/symphony-local/users.properties
```

```properties
testuser=testuser123!
```

Create the file with the role names, which have to be exactly these:

```sh
nano ~/symphony-local/roles.properties
```

```properties
testuser=GRP_SYMPHONY,GRP_SYMPHONY_ADMIN
```

Create a file with the settings of the backend:

```sh
nano ~/symphony-local/backend.env
```

```sh
# The password of the database user from step 4.3
export SYMPHONY_DB_PASSWORD=symphony
export SYMPHONY_USERS_FILE=$HOME/symphony-local/users.properties
export SYMPHONY_ROLES_FILE=$HOME/symphony-local/roles.properties
# Maximum memory. Adjust it to your machine, but don't use more than 50% of the memory that WSL has,
# as it can cause WSL to kill the process.
export JDK_JAVA_OPTIONS="-Xmx4G"
```

The files hold passwords in plain text, so make them readable only by you:

```sh
chmod 600 ~/symphony-local/*
```

The database address and user name need no setting here: the defaults are `jdbc:postgresql://localhost:5432/symphony`
and `symphony`, as created in step 4.3.

### 6. Create and Populate Cache, Config and Data Directories

#### 6.1 Cache directories

```sh
sudo mkdir -p /app/config/symphony /var/cache/symphony/data
sudo chown -R $USER:$USER /app /var/cache/symphony
```

#### 6.2 Config directory

Create global properties:

```sh
nano /app/config/symphony/symphony-global.properties
```

Content:

```properties
symphony.user=GRP_SYMPHONY
symphony.admin=GRP_SYMPHONY_ADMIN

# Allow public (unauthenticated) read-only access to the public map viewer ("tittskåp").
# Opt-in feature: must be disabled by default and enabled per deployment.
symphony.public_access=false

# Mandatory setting to override specifying which _NationalArea_ definitions to fetch
areas.countrycode=SWE

# Commonness indices below this value will cause the component to be excluded from the calculation report sheet
calc.rarity_index.threshold=0
calc.sankey_chart.link_weight_threshold=0.001

# Some common options are:
# - LZW (fairly quick, decent compression)
# - Deflate (slower, better compression),
# - PackBits (fast, lower compression)
# and then there is ZSTD, JPEG, ZLib, etc. (see
# GeoTiffWriteParams#getCompressionTypes() for exhaustive list)
calc.result.compression.type=LZW
calc.result.compression.quality=1.00

data.cache_dir=/var/cache/symphony/data

# The below refers to SLD stylesheets stored in resources
data.styles.ecosystem=styles/ecosystem.xml
data.styles.pressure=styles/pressure.xml
data.styles.result=styles/result-style.xml
data.styles.comparison=styles/comparison.xml

data.source.crs=EPSG:3035

# Normally overridden in /app/config/symphony/
api.base_url = http://localhost:8080
api.base_path = /symphony-ws/service
# For domain normalization histogram generation
calc.normalization.histogram.percentile=95

# Size of JAI tile cache. In MB (defaults to 1024 MB)
calc.jai.tilecache.capacity=4096

# Prune calculation results older than this many days
# Disabled by default. Enable by specifying this property,
# setting to 0 will prune as often as possible (once per day)
## calc.dbpurge_calculation_max_age_days=182

meta.default_language=en
```

#### 6.3 Data directory

Automated download + extraction (recommended)  
**Run the following commands in your terminal**:  
Create the target directory

```sh
sudo mkdir -p /app/data/symphony/summary-models
```

Download the raster package directly

```sh
wget -O /tmp/MSP-Symphony_sv_Baseline2019.zip
"https://www.havochvatten.se/download/18.5d3a53bc19898be468f88d96/17556123091
64/MSP-Symphony_sv_Baseline2019.zip"
```

Extract everything directly into the correct location

```sh
sudo unzip /tmp/MSP-Symphony_sv_Baseline2019.zip -d /app/data/symphony/
```

Clean up the zip file (optional)

```sh
rm /tmp/MSP-Symphony_sv_Baseline2019.zip
```

Make the entire folder (and all files inside it) readable by everyone, while allowing only the
owner to modify them

```sh
sudo chmod -R 755 /app/data/symphony
```

(Optional) Summary models for the overview in the band selection: put the JSON configs in
`/app/data/symphony/summary-models/<baseline name>/ecosystem/` and `.../pressure/`, where the folder name
is the name of the baseline version in the database (case-insensitive). Without them the overview is
hidden, but keep the empty `summary-models` directory, or the health check at `/q/health` reports `DOWN`.
They are read when the backend starts, so restart it after adding them. See
[SUMMARY_MODELS.md](SUMMARY_MODELS.md).

### 7. Start the Backend

The backend is built for PostgreSQL 17 and does not start with an older version unless you say which one you have.
Ubuntu 24.04 comes with PostgreSQL 16 and Ubuntu 22.04 with 14. Check yours:

```sh
psql --version
```

If you have built Symphony 1.x in this checkout, remove the old build once, or the backend does not start:

```sh
cd ~/repos/MSP-Symphony/symphony-ws
mvn clean
```

Start the backend in development mode. Replace `16` with the main version number that you got (14 or later):

```sh
source ~/symphony-local/backend.env
cd ~/repos/MSP-Symphony/symphony-ws
mvn quarkus:dev -Dquarkus.datasource.db-version=16
```

The first start takes a while, since Maven downloads the dependencies. The backend is up when the log says
`Listening on: http://127.0.0.1:8080`. Check it in another terminal, the answer is `PONG`:

```sh
curl http://127.0.0.1:8080/symphony-ws/service/ping
```

The log also warns that the session key is public. That is fine for development on your own machine.

Changes in the Java code take effect at the next request, without a restart. Stop the backend with Ctrl+C.

### 8. Frontend Setup

Install npm and angular first if you don't have it installed already:  
https://nodejs.org/en/download

#### Download and install nvm:

```sh
curl -o- https://raw.githubusercontent.com/nvm-sh/nvm/v0.40.5/install.sh |
bash
```

in lieu of restarting the shell

```
\. "$HOME/.nvm/nvm.sh"
```

#### Download and install Node.js:

```sh
nvm install 24
```

Verify the Node.js version. Should print version (e.g. `v24.16.0`):

```sh
node -v
```

Verify npm version. Should print version (e.g. `11.13.0`):

```sh
npm -v
```

#### Install angular client:

```sh
npm install -g @angular/cli
```

Then:

```sh
cd ~/repos/MSP-Symphony/frontend
npm install
```

Run frontend:

```sh
PROXY_TARGET=local ng serve --ssl=false
```

`PROXY_TARGET=local` makes the development server forward API calls and batch progress to the backend on
`http://127.0.0.1:8080` (see `proxy.conf.js`).

Open http://localhost:4200 in the browser and log in as `testuser`.

## Troubleshooting

### PostgreSQL / Database

- Peer authentication failed → Restart PostgreSQL after editing pg_hba.conf
- ~~Baseline scripts fail → Run them with sudo -u postgres~~ (inadequate, see [TODO](#44-populate-database))

### Backend

- `was configured to run with a database version of at least` → Start it with your PostgreSQL version, see [step 7](#7-start-the-backend)
- Startup error that names `SYMPHONY_...` → Run `source ~/symphony-local/backend.env` in the same terminal first
- Database connection fails → Check that PostgreSQL is running and that the password in `~/symphony-local/backend.env` is right
- 401 Login error → Check the user name, password and role names in the files from [step 5](#5-add-application-user-for-login)
- areas.countrycode error → Ensure line is uncommented in `/app/config/symphony/symphony-global.properties`
- Slow layers / cache errors → Verify /var/cache/symphony/data exists and is writable

### General
- Application feels slow → Increase -Xmx in `~/symphony-local/backend.env` if you have enough RAM
- Layers don't show correctly → Clear browser cache + reload page
