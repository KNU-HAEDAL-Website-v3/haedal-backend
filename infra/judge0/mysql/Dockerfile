FROM judge0/judge0:1.13.1
USER root
WORKDIR /api

# Judge0 CE 1.13.1 ships Ruby 2.7 on amd64. Build mysql2 against Connector/C.
ADD --checksum=sha256:35553f32dea247f40e2c1e5b9c23f7f1f39416e3f13de52c94d5cc9512f096a9 https://archive.debian.org/debian/pool/main/m/mariadb-10.3/libmariadb3_10.3.34-0+deb10u1_amd64.deb /tmp/client.deb
ADD --checksum=sha256:89eef9d2b7747cb46e3571528dd2749991147a78c9bdc2ec1976498c41b04bd1 https://archive.debian.org/debian/pool/main/m/mariadb-10.3/libmariadb-dev_10.3.34-0+deb10u1_amd64.deb /tmp/dev.deb
ADD --checksum=sha256:70f447d45d6b3cc16b00f7dd30366f708a81b4093a35d026ff7135d778d8da33 https://rubygems.org/gems/mysql2-0.5.6.gem /tmp/mysql2-0.5.6.gem
RUN dpkg-deb -x /tmp/client.deb / && dpkg-deb -x /tmp/dev.deb / && ldconfig && \
    gem install --local /tmp/mysql2-0.5.6.gem --no-document -- --with-mysql-config=/usr/bin/mariadb_config

COPY database.yml config/database.yml
COPY smoke.rb import.rb /api/mysql/
COPY patch.rb /tmp/patch.rb
RUN ruby /tmp/patch.rb && bundle check && bundle exec ruby -rmysql2 -e 'puts Mysql2::Client.info'
USER judge0
