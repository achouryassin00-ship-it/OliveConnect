const application = db.getSiblingDB(process.env.MONGO_INITDB_DATABASE);
application.createUser({
  user: "olive_app",
  pwd: process.env.MONGO_APP_PASSWORD,
  roles: [{ role: "readWrite", db: application.getName() }]
});
