const database = process.env.MONGO_APP_DATABASE;
if (!database || !process.env.MONGO_APP_USER || !process.env.MONGO_APP_PASSWORD) {
  throw new Error('Mongo application credentials are required');
}
db.getSiblingDB(database).createUser({
  user: process.env.MONGO_APP_USER,
  pwd: process.env.MONGO_APP_PASSWORD,
  roles: [{ role: 'readWrite', db: database }]
});
