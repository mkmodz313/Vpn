// Usage: node hash-password.js 'your-admin-password'  -> prints the bcrypt hash for ADMIN_PASSWORD_HASH
const bcrypt = require('bcryptjs');
if (!process.argv[2]) { console.error('Usage: node hash-password.js <password>'); process.exit(1); }
console.log(bcrypt.hashSync(process.argv[2], 12));
