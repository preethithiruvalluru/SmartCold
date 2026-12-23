# Runs once inside the MySQL container. The backend account cannot create or delete tables.
MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql -u root <<SQL
CREATE USER 'smartcold_app'@'%' IDENTIFIED BY '$APP_PASSWORD';
GRANT SELECT, INSERT, UPDATE, DELETE ON smartcold.* TO 'smartcold_app'@'%';
SQL
