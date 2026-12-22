<img alt="Screenshot" src=".github/screenshot.jpg" style="drop-shadow(16px 16px 10px black)">

# Symphony: A tool for ecosystem-based marine spatial planning

Symphony is a method developed by the Swedish Agency for Marine and Water Management (SwAM), to quantitatively weigh 
ecosystems and environmental pressures. With Symphony, the cumulative environmental impact from different marine spatial
planning (MSP) options can be objectively compared. Cumulative environmental impact refers to the combined pressure from
different kinds of human activities on the marine ecosystems. This cumulative impact indicates the consequences for the
environment. In this way, marine spatial plans can be developed with an ecosystem approach.

This repository contains a specific implementation conceived as an application facilitating building and evaluation 
of Symphony scenarios, continually developed at the agency since 2019. For more details on the science behind the Symphony
method see the [project web page at the Swedish Agency for Marine and Water Management](https://www.havochvatten.se/en/eu-and-international/marine-spatial-planning/swedish-marine-spatial-planning/the-marine-spatial-planning-process/development-of-plan-proposals/symphony---a-tool-for-ecosystem-based-marine-spatial-planning.html).

## Features overview

The system is designed to make it as easy and convenient as possible to carry out sophisticated cumulative impact 
analysis,
with special emphasis on the building and comparison of different scenarios. This way, marine planners and managers can get an overview of current environmental impact across geagraphy and also get an estimate on environmental consequences of different planning decisions (scenarios). The main features include:

- View individual data layers (ecosystem component maps and human pressure maps)
- Create polygons for further analysis
- Perform baseline scenario analysis over an arbitrary geographical region (uploaded or drawn polygons, single or 
  grouped)
- View (and export) graphical and statistical measures of analysis results, including Sankey 
  charts of the impact relationship between components, and cumulative impact of individual components
- Apply, view, select, and edit sensitivity matrices used for analysis 
- Choose among different result normalization methods, including the ability to specify a user-defined custom 
  normalization value
- Apply linear transformations over arbitrary regions in a scenario ( $x' = A x + B$, where $x$ is the component 
  intensity at the data point and $x'$ the actual value used in the cumulative impact analysis)
- Create persistent scenarios consisting of arbitrary numbers of transformed subareas
- Compare two scenario analyses result side-by-side, including relative differences in graphical and tabular form 
- Ability to make use of user-drawn custom polygons, or upload a polygon definition created in another GIS tool

## Architectural overview

The system has been conceived according to SWaM development standards. In concrete terms this implies a web 
architecture with a Java backend built on [Quarkus](https://quarkus.io/) and a frontend built as an SPA
using Angular. Persistent data is managed using JPA and stored in a PostgreSQL database (with spatial extensions) and 
raster data on a filesystem. Users log in with a form in the frontend. The backend checks the password against an LDAP
directory or, in an installation without LDAP, a users file (see [Building](#backend)).

### Implementation recommendations

The backend is a standalone Java application on Quarkus 3.40 and needs no application server. It requires Java 21, both
to build it and to run it.  
The database has to be PostgreSQL 17 or later with PostGIS. With an older server the default build stops at startup,
see [Building for an older PostgreSQL](#building-for-an-older-postgresql).  
At SwAM the frontend is served separately using Apache, although any web server capable of serving static content 
will do (see [Frontend](#frontend-1) below).

The frontend is realized as an Angular application (v 21), built with Node 24

## Getting the source

There are some test and benchmark code which relies on test resources. For practical reasons these are stored in a 
separate [repository](https://github.com/havochvatten/MSP-Symphony-Testdata.git) and added as a Git submodule. 
Therefore, if you would like to run said tests and benchmark code you need to do a recursive clone of this 
repository, like so:
```
git clone --recurse-submodules https://github.com/havochvatten/MSP-Symphony.git
```

Alternatively (if you are cloning through an IDE or such which doesn't allow you to specify the `--recurse-submodules` flag), you can do
```
git submodule update --init 
```
after doing a regular (non-recursive) clone.

## Building

### Backend

The backend is located in the `symphony-ws` directory and is a standard single-module Maven project. It needs Maven 3.9.9
or later. How users log in is chosen when it is built:

| Build | Command | Login |
|---|---|---|
| Default | `mvn clean package -DskipTests` | LDAP directory |
| Local, for development and small installations without LDAP | `mvn clean package -DskipTests -Dquarkus.profile=local`, after setting two variables, see below the table | Users file. API clients can also use HTTP Basic |

```
cd symphony-ws
mvn clean package -DskipTests
```
Keep `clean`: files left from a build of version 1.x make the new build fail.

The result is the directory `target/quarkus-app`. Always copy the whole directory: `quarkus-run.jar` in it does not work
without the files beside it. Both builds end up in the same place, so the last one replaces the other.

The local build needs two variables when you build it: the full paths that the [users file and the roles
file](#users-and-roles) will have on the machine that runs the backend. The files do not have to exist yet:
```
export SYMPHONY_USERS_FILE=/path/to/users.properties
export SYMPHONY_ROLES_FILE=/path/to/roles.properties
mvn clean package -DskipTests -Dquarkus.profile=local
```
Without them the build stops with `Could not expand value SYMPHONY_USERS_FILE` (or `SYMPHONY_ROLES_FILE`). The paths become
part of the build, and setting the variables when you start the backend does not change them. To use another path, build
again. The contents of the files are read at every start, so after a change to them a restart is enough.

An installation that uses the local build has to:

- set a [session key](#session-key) of its own
- protect the users file, see [Users and roles](#users-and-roles)
- have the proxy on the same machine, or change the address that the backend listens on, see [Reverse proxy](#reverse-proxy).

`-Dquarkus.profile=local` is only needed when you build. The result starts in the same way as the default build.

For development, `mvn quarkus:dev` starts the local variant from the source code and picks up changes as you save them. It
needs the same variables as the local build, all of them set when you start it (see
[Configure the backend](#1-configure-the-backend)). The [quickstart for Windows](docs/QUICKSTART_Windows.md) goes through
all the steps.

Without `-DskipTests` the build also runs the tests, which need a container runtime. See the section on
[Tests](#testing) below.

#### Building for an older PostgreSQL

The database version is fixed at build time. If the server is older than the version the backend was built for, the backend
stops at startup with the message `was configured to run with a database version of at least '17.0.0'`. For PostgreSQL 14, 15 or
16, state the version when you build, for example:
```
mvn clean package -DskipTests -Dquarkus.datasource.db-version=16
```

### Frontend

The frontend is managed by Angular CLI, and should thus behave like any other Angular CLI-project. There is more 
extensive information in [frontend/README](frontend/README.md), but in short a production build should 
be a matter of:
```
cd frontend
npm install -g @angular/cli
npm install
ng build
```
The build artifacts will end up in the `frontend/dist` directory.

`npm install` installs a pre-commit hook that formats staged files under `frontend/src` with Prettier. HTML templates are left out (see `frontend/.prettierignore`), since Prettier can change their rendered whitespace.

To hide the one-time formatting commit from local blame, run `git blame --ignore-revs-file .git-blame-ignore-revs <file>` (GitHub applies the file automatically). Avoid setting `blame.ignoreRevsFile` in your git config: `git blame` then fails on any checkout that predates the file.

For frontend development there is also the Angular CLI development server, see the frontend README for more details. 

## Configuration and Deployment

### Backend

There are a few steps needed to get the backend up and running:

#### 1. Configure the backend

The installation settings are environment variables:

| Variable | Default | Meaning |
|---|---|---|
| `SYMPHONY_DB_URL` | none, required (local build: `jdbc:postgresql://localhost:5432/symphony`) | JDBC URL of the database |
| `SYMPHONY_DB_USER` | none, required (local build: `symphony`) | Database user |
| `SYMPHONY_DB_PASSWORD` | none, required | Password of the database user |
| `SYMPHONY_SESSION_KEY` | none, required (local build: can be left out for development) | Secret key that encrypts the session cookie, at least 16 characters. See [Session key](#session-key) |
| `SYMPHONY_TRUSTED_PROXIES` | `127.0.0.1` | Addresses of the reverse proxies whose `X-Forwarded-*` headers are trusted, separated by commas. See [Reverse proxy](#reverse-proxy) |
| `SYMPHONY_LDAP_URL` | none, required | Default build only. URL of the directory, for example `ldaps://ldap.example.org:636`. See [Users and roles](#users-and-roles) |
| `SYMPHONY_LDAP_USER_BASE_DN` | none, required | Default build only. DN that the users are directly below |
| `SYMPHONY_LDAP_GROUP_BASE_DN` | none, required | Default build only. DN that the groups are below |
| `SYMPHONY_LDAP_BIND_DN` | empty | Default build only. Account that searches the directory. Empty means an anonymous search |
| `SYMPHONY_LDAP_BIND_PASSWORD` | empty | Default build only. Password of that account |
| `SYMPHONY_LDAP_CACHE_MAX_AGE` | `60s` | Default build only. How long a user's groups are remembered. A user who is removed from a group can keep the access for this long. While the directory is away, a logged-in user is stopped when this time has passed since the user was last looked up. See [Users and roles](#users-and-roles) |
| `SYMPHONY_LDAP_CACHE_SIZE` | `1000` | Default build only. How many users are remembered |
| `SYMPHONY_USERS_FILE` | none, required | Local build only, and read when you [build](#backend), not at start. Path of the file with user names and passwords |
| `SYMPHONY_ROLES_FILE` | none, required | Local build only, and read when you [build](#backend), not at start. Path of the file with the roles of each user |
| `SYMPHONY_LOG_FILE_ENABLED` | `false` | `true` also writes the log to a file |
| `SYMPHONY_LOG_FILE` | `/var/opt/symphony-ws/log/symphony-ws.log` | The log file |

They are defined in [application.properties](symphony-ws/src/main/resources/application.properties).

Set them in the environment that the backend is started from, see [Start the backend](#6-start-the-backend). The
exceptions are `SYMPHONY_USERS_FILE` and `SYMPHONY_ROLES_FILE`, which have to be set when you [build](#backend).

##### Users and roles

The backend grants access based on the exact role names `GRP_SYMPHONY` and `GRP_SYMPHONY_ADMIN`.

With LDAP, a user logs in with the `cn` of an entry directly below `SYMPHONY_LDAP_USER_BASE_DN`. The roles are the `cn` of the
`groupOfNames` entries below `SYMPHONY_LDAP_GROUP_BASE_DN` that have the user's DN as a `member`. Groups within groups do not
count. A directory with another layout needs other values for the `quarkus.security.ldap.*` properties in
`application.properties`.

The directory has to be reachable for as long as users work, not only when they log in. The backend looks up each user
again when `SYMPHONY_LDAP_CACHE_MAX_AGE` has passed since the last lookup, also a user who is active all the time. If the
directory is away at that moment, the user's requests fail with status 500 until it is back. The same session then works
again, without a new login. An outage shorter than the cache age hits some of the logged-in users, a longer one hits all of
them. With a longer cache age an outage hits fewer users, but a user who is removed from a group keeps the access for as long.

Use an `ldaps://` address. With `ldap://` the users' passwords cross the network unencrypted. The host name in the
address has to match the directory's certificate, and Java has to trust that certificate. For a certificate from an internal
CA, make a trust store with the CA's certificate. The command asks for a new password, and then whether to
trust the certificate. Answer `yes`:
```
keytool -importcert -alias ldap-ca -file ca.cer -keystore truststore.p12 -storetype PKCS12
```
Then start the backend with these two flags before `-jar`. Both are needed:
```
-Djavax.net.ssl.trustStore=/path/to/truststore.p12 -Djavax.net.ssl.trustStorePassword=PASSWORD
```
If the certificate is not trusted, every login fails with status 500, and the log says `PKIX path building failed`.

The local build reads two files. `SYMPHONY_USERS_FILE` has a password in plain text for each user, so keep it outside
the repository and readable only by the user that runs the backend (`chmod 600`):
```
testuser=choose-a-password
```
`SYMPHONY_ROLES_FILE` has the roles:
```
testuser=GRP_SYMPHONY,GRP_SYMPHONY_ADMIN
```

User names are stored in lower case and without spaces around them, however the user types them at login. The names in a
users file have to be in lower case, or the backend does not start.

##### Session key

The login is kept in an encrypted cookie, not on the server. `SYMPHONY_SESSION_KEY` is the key. Make a random one, once for
each installation:
```
openssl rand -base64 48
```
- Keep it as secret as a password, outside the repository. Whoever has the key can forge a login as any user.
- Keep it the same after a restart, and the same on every node if there are several. A new key logs everyone out.
- The default build does not start without it. The local build does, but then with a key that is public in this
  repository, so anyone who can reach the backend can forge a login. It logs a warning when that key is in use.

##### Reverse proxy

The backend speaks plain HTTP and is meant to run behind a web server that handles TLS (see [Frontend](#frontend-1) below).

- **Secure cookie.** The session cookie only gets the `Secure` flag if the proxy sends `X-Forwarded-Proto: https`, and sends
  it from an address in `SYMPHONY_TRUSTED_PROXIES`. Apache does not send that header by default. It needs
  `RequestHeader set X-Forwarded-Proto https`, as in the example virtual host file.
- **Proxy on the same machine.** The default build accepts connections on all network interfaces. Set
  `QUARKUS_HTTP_HOST=127.0.0.1`, so that nobody can reach the backend without going through the proxy. The local build
  only accepts connections from the same machine to begin with.
- **Proxy on another machine.** Set `SYMPHONY_TRUSTED_PROXIES` to the IP address of the proxy, and let the firewall accept
  connections to the backend's port from that address only. The traffic between the two machines is not encrypted. The
  local build also needs `QUARKUS_HTTP_HOST=0.0.0.0`, or the address of one network interface.

##### Log files

The log goes to standard output. With `SYMPHONY_LOG_FILE_ENABLED=true` it is also written to a file, which is rotated
every day, at every restart and when it grows large. The backend never deletes log files from earlier dates, so use
logrotate or something similar to remove them.

#### 2. Populate the database

In order for the system to work the database need to be populated with data. Separate instructions for this 
procedure is provided in [DataImportREADME](database/DataImportREADME.md).

Leave the last part, [Precalculate normalization parameters](database/DataImportREADME.md#precalculate-normalization-parameters),
until the backend and the [frontend](#frontend-1) are running.

#### 3. Override the application runtime configuration properties

The file `/app/config/symphony/symphony-global.properties` (`C:\app\config\symphony\symphony-global.properties` on 
Windows) can be used to override the default application properties bundled in the resource 
[symphony-global.properties](symphony-ws/src/main/resources/symphony-global.properties). At least
_areas.countrycode_ has to be set there, since it has no default. To read another file instead, start Java with
`-Dse.symphony.global=/path/to/file` before `-jar`. The file is read at startup.

#### 4. Java VM Runtime flags

Always set the maximum heap size, for example `-Xmx10G`. Without it the JVM may use up to a quarter of the machine's
memory, and in our load tests the backend then used more memory than it did on WildFly, which had a limit. It is a very
good idea to give the system ample heap space to work with, at least a few GBs.

`-Djava.awt.headless=true` is recommended on servers, since the backend draws images without a screen. No other flags
are needed. In particular, no `--add-opens` or `--add-exports`.

The system assumes that all strings related to area polygons are in UTF-8 encoding. From Java 18 the JVM uses UTF-8
as its default charset on every platform (also for data read from the database), so `-Dfile.encoding=UTF-8` is no
longer needed, although it does no harm.

#### 5. Configure summary models

Summary models define a step-based pipeline that transforms multiple source raster bands (ecosystem or pressure) 
into a single output heatmap. This is done by aggregating bands using operations like `MEAN`, `MAX`, or `SUM`, 
and optionally applying normalization.

For detailed information on how to create and maintain these configuration files, see the 
[Summary Model Configuration Guide](docs/SUMMARY_MODELS.md).

The models are optional, but their directory has to exist, even if it is empty. Otherwise the health check in the next step
reports `DOWN`. The directory is `/app/data/symphony/summary-models`, unless _data.summary_models_dir_ in
`symphony-global.properties` says something else.

#### 6. Start the backend

Set the variables from step 1 and start the backend with the flags from step 4 (and those for the LDAP trust store, if you
need one):
```
export SYMPHONY_DB_URL=jdbc:postgresql://DATABASE-HOST:5432/symphony
export SYMPHONY_DB_USER=DATABASE-USER
# and the other variables that your build requires
java -Xmx10G -Djava.awt.headless=true -jar quarkus-app/quarkus-run.jar
```
It listens on port 8080. `QUARKUS_HTTP_PORT` changes the port. To check that it is running, open
`http://127.0.0.1:8080/symphony-ws/service/ping`, which answers `PONG`.

The health checks for the database, the image library and the data directories are at `http://127.0.0.1:8080/q/health`. That
address is outside `/symphony-ws`, so the example proxy configuration does not make it public.

### Upgrading from 1.x

Version 1.x ran on the WildFly application server, and the backend now runs on its own. The move does not change the
database schema.

1. **Check the version of PostgreSQL.** See [Building for an older PostgreSQL](#building-for-an-older-postgresql).
2. **Build the backend.** See [Building](#backend), and use the PostgreSQL version from step 1 if it is older than 17. In a
   checkout that you used for 1.x, run `mvn clean` once in `symphony-ws`, also before `mvn quarkus:dev`. Files left from the old build make the new one fail.
   If 1.x used WildFly's file-based user store instead of LDAP, the local build is the replacement. Decide where its two files
   will be on the server first: their paths have to be set in `SYMPHONY_USERS_FILE` and `SYMPHONY_ROLES_FILE` when you build. Enter
   the users again in the two files, see [Users and roles](#users-and-roles).
3. **Prepare the settings.** The data source, the security domain and the JVM flags in WildFly are replaced by the variables and flags
   in [Backend](#backend-1) above. `symphony-global.properties` and `-Dse.symphony.global` work as before,
   except that `socket.base_url` is no longer used and can be removed.
4. **Prepare the proxy configuration.** The backend now speaks plain HTTP on port 8080, and the proxy has to send `X-Forwarded-Proto`. Compare
   with the [example virtual host file](example-config/apache/vhosts.d/example-vhost.conf).
5. **Look for user names with upper case letters or spaces around them.** The database holds the name of the user who owns each
   scenario, calculation and so on. The backend now always uses the name in lower case and without spaces around it, so work
   stored under a name with upper case letters or such spaces is no longer found. These queries only read. The first counts
   the rows to change:
   ```sql
   SELECT 'scenario' AS "table", count(*) FROM symphony.scenario WHERE owner <> lower(trim(owner))
   UNION ALL SELECT 'scenariosnapshot', count(*) FROM symphony.scenariosnapshot WHERE owner <> lower(trim(owner))
   UNION ALL SELECT 'calculationresult', count(*) FROM symphony.calculationresult WHERE cares_owner <> lower(trim(cares_owner))
   UNION ALL SELECT 'userdefarea', count(*) FROM symphony.userdefarea WHERE uda_owner <> lower(trim(uda_owner))
   UNION ALL SELECT 'sensitivitymatrix', count(*) FROM symphony.sensitivitymatrix WHERE sensm_owner <> lower(trim(sensm_owner))
   UNION ALL SELECT 'compoundcomparison', count(*) FROM symphony.compoundcomparison WHERE cmp_owner <> lower(trim(cmp_owner))
   UNION ALL SELECT 'batchcalculation', count(*) FROM symphony.batchcalculation WHERE owner <> lower(trim(owner))
   UNION ALL SELECT 'usersettings', count(*) FROM symphony.usersettings WHERE "user" <> lower(trim("user"));
   ```
   The second has to return no rows. A user it lists has settings under more than one spelling. Keep one of those rows and delete
   the others, or the update in step 7 fails:
   ```sql
   SELECT lower(trim("user")), count(*) FROM symphony.usersettings GROUP BY lower(trim("user")) HAVING count(*) > 1;
   ```
6. **Stop version 1.x** and back up the database. Then run both queries in step 5 again, since version 1.x can store new
   names of these kinds for as long as it runs.
7. **Change the names to lower case without spaces around them,** unless every count is 0:
   ```sql
   BEGIN;
   UPDATE symphony.scenario           SET owner       = lower(trim(owner))       WHERE owner       <> lower(trim(owner));
   UPDATE symphony.scenariosnapshot   SET owner       = lower(trim(owner))       WHERE owner       <> lower(trim(owner));
   UPDATE symphony.calculationresult  SET cares_owner = lower(trim(cares_owner)) WHERE cares_owner <> lower(trim(cares_owner));
   UPDATE symphony.userdefarea        SET uda_owner   = lower(trim(uda_owner))   WHERE uda_owner   <> lower(trim(uda_owner));
   UPDATE symphony.sensitivitymatrix  SET sensm_owner = lower(trim(sensm_owner)) WHERE sensm_owner <> lower(trim(sensm_owner));
   UPDATE symphony.compoundcomparison SET cmp_owner   = lower(trim(cmp_owner))   WHERE cmp_owner   <> lower(trim(cmp_owner));
   UPDATE symphony.batchcalculation   SET owner       = lower(trim(owner))       WHERE owner       <> lower(trim(owner));
   UPDATE symphony.usersettings       SET "user"      = lower(trim("user"))      WHERE "user"      <> lower(trim("user"));
   COMMIT;
   ```
   Then run the first query once more. Every count now has to be 0.
8. **Switch the backend, the frontend and the proxy configuration at the same time.** The login request has a new format, so the old
   frontend does not work with the new backend, or the other way round. If you have to go back to 1.x, put all three back. The database
   does not have to be restored. The names stay as changed in step 7, though, and 1.x treats `Anna` and `anna` as different users,
   so everyone then has to log in with their name in lower case and without spaces around it.

Everyone has to log in again once after the switch. Users who have Symphony open in a browser tab have to reload the page
first.

### Frontend

In the interest of efficiency the frontend may be served by a separate frontend server. In the case of Apache 
an example virtual host file is included [here](example-config/apache/vhosts.d/example-vhost.conf). To maintain the 
same-origin policy and avoid CORS issues the frontend server needs to proxy REST API calls. The above sample Apache 
configuration file illustrates how to accommodate this.

The file is written for a backend on the same machine and needs the Apache modules `ssl`, `proxy`, `proxy_http`,
`proxy_wstunnel`, `headers` and `rewrite`. It forwards two addresses: `/symphony-ws/service` (the REST API) and
`/socket/batch-status` (a WebSocket that shows the progress of batch calculations).

The production build gives the scripts, stylesheets and images in its root a content hash in the file name, but not 
`index.html` or the files under `assets/` (translations, branding config, logos). The sample configuration therefore 
makes browsers check those files with the server on every load. Without such a rule browsers can keep the previous 
release's translations after an update, and show raw keys such as `funding-disclaimer.heading` for new texts until 
the user empties the cache.

If you add a `Content-Security-Policy` header, it has to allow the following, or parts of the application stop working 
without any error on the server:

- `frame-ancestors 'self'`: the report window shows the report in a same-origin frame, and Print depends on it.
- `blob:` in `img-src`: the map draws results and data layers from in-memory images.
- `https://fonts.googleapis.com` in `style-src` and `https://fonts.gstatic.com` in `font-src`: fonts and icons.
- `'unsafe-hashes'` and the hash of `this.media='all'` in `script-src`: the inline `onload` handler that the build 
  puts in `index.html` to load the stylesheet. For the 1.26.0 build that is 
  `'sha256-MhtPZXr7+LpJUY5qtMutB+qWfQtMaPccfe7QXtCcEYc='`; the browser console names the expected hash if it changes.
- `wss://<your host>` in `connect-src`, for the batch-status WebSocket.

For example:

```
Header always set Content-Security-Policy \
    "default-src 'self'; \
     script-src 'self' 'unsafe-hashes' 'sha256-MhtPZXr7+LpJUY5qtMutB+qWfQtMaPccfe7QXtCcEYc='; \
     style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; \
     img-src 'self' data: blob: https:; \
     font-src 'self' data: https://fonts.gstatic.com; \
     connect-src 'self' wss://myserver.domain.org; \
     frame-ancestors 'self'"
```


## Testing

For the backend there are unit tests and tests exercising the REST API. Which one to run is controlled through a 
pair of Maven profiles.

The _skip-apitests_ profile is active by default, so a plain `mvn test` runs the unit tests only:
```
mvn test
```
To run only the API tests activate the _only-apitests_ profile:
```
mvn test -Ponly-apitests
```
To run both the unit tests and the API tests, define the `apitests` property:
```
mvn test -Dapitests
```

The unit tests read test data from the Git submodule, see [Getting the source](#getting-the-source).

### Containers for the unit tests

Some of the unit tests start the backend with a PostgreSQL database in a container (Quarkus calls this Dev Services). The
container is created and removed automatically. The first run downloads the image. You need Docker or Podman:

- **Docker** works without any settings.
- **Podman** has to offer its API on a socket. On Linux with rootless Podman, start the socket of your user and point the
  tests at it:
  ```
  systemctl --user enable --now podman.socket
  export DOCKER_HOST=unix://$XDG_RUNTIME_DIR/podman/podman.sock
  export TESTCONTAINERS_RYUK_DISABLED=true
  ```
  The last line turns off a clean-up container that can fail to start with rootless Podman. If a test run is killed, remove
  the database container yourself.

### REST API tests

The API tests call a backend that is already running, by default at `http://localhost:8080/symphony-ws/service`. It has to
be a [local build](#backend), since most of the tests log in with HTTP Basic. The tests were written for one particular set of
data, so some of them fail on a database with other data.

The tests need the credentials of two users in the four properties *symphony.username*, *symphony.password*,
*symphony.adminusername*, and *symphony.adminpassword*:
```
mvn test -Ponly-apitests -Dsymphony.username=XXXX -Dsymphony.password=YYYY \
    -Dsymphony.adminusername=ZZZZ -Dsymphony.adminpassword=WWWW
```

The tests do not read `/app/config/symphony/symphony-global.properties`. To test a backend at another address, put the
address in a properties file of your own and add `-Dse.symphony.global=/path/to/file`:
```
api.base_url=http://localhost:8090
```
The file can also hold the four properties above. A value in the file takes precedence over a `-D` flag.

### Frontend tests

There are also frontend tests, see [frontend/README](frontend/README.md) for more details.

### Swagger

The REST classes have OpenAPI annotations, but since release 1.3 no API documentation is generated from them and there is
no Swagger UI. Reintroducing the 'Swagger UI' capability is being considered.

## How to cite

If you use Symphony in your work, please cite it. GitHub generates a ready-made citation (APA and BibTeX) from
[CITATION.cff](CITATION.cff): use the **Cite this repository** button in the sidebar of the repository page.

Written out, with the year and version of the release you used:

> Swedish Agency for Marine and Water Management (YYYY). Symphony Open "MSP-Symphony" (Version X.Y.Z) [Source code]. https://github.com/havochvatten/MSP-Symphony

In Swedish:

> Havs- och vattenmyndigheten (ÅÅÅÅ). Symphony Open "MSP-Symphony" (Version X.Y.Z) [Källkod]. https://github.com/havochvatten/MSP-Symphony

## License

Symphony is licensed under the 2.0 version of the Apache License, see [LICENSE](LICENSE).
