package bd.shad.cloud

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import bd.shad.skin.Skin

/** The signs of this part: thin lines in the look of Gallery, else its own full ones. */
object Ic {
    private val thin get() = Skin.now != null
    val Add get() = if (thin) Icons.Outlined.Add else Icons.Filled.Add
    val Android get() = if (thin) Icons.Outlined.Android else Icons.Filled.Android
    val ArrowBack get() = if (thin) Icons.Outlined.ArrowBack else Icons.Filled.ArrowBack
    val ArrowDownward get() = if (thin) Icons.Outlined.ArrowDownward else Icons.Filled.ArrowDownward
    val ArrowUpward get() = if (thin) Icons.Outlined.ArrowUpward else Icons.Filled.ArrowUpward
    val Backup get() = if (thin) Icons.Outlined.Backup else Icons.Filled.Backup
    val Check get() = if (thin) Icons.Outlined.Check else Icons.Filled.Check
    val ChevronRight get() = if (thin) Icons.Outlined.ChevronRight else Icons.Filled.ChevronRight
    val CleaningServices get() = if (thin) Icons.Outlined.CleaningServices else Icons.Filled.CleaningServices
    val ClearAll get() = if (thin) Icons.Outlined.ClearAll else Icons.Filled.ClearAll
    val Close get() = if (thin) Icons.Outlined.Close else Icons.Filled.Close
    val Cloud get() = if (thin) Icons.Outlined.Cloud else Icons.Filled.Cloud
    val CloudQueue get() = if (thin) Icons.Outlined.CloudQueue else Icons.Filled.CloudQueue
    val CloudSync get() = if (thin) Icons.Outlined.CloudSync else Icons.Filled.CloudSync
    val CloudUpload get() = if (thin) Icons.Outlined.CloudUpload else Icons.Filled.CloudUpload
    val CreateNewFolder get() = if (thin) Icons.Outlined.CreateNewFolder else Icons.Filled.CreateNewFolder
    val Delete get() = if (thin) Icons.Outlined.Delete else Icons.Filled.Delete
    val Description get() = if (thin) Icons.Outlined.Description else Icons.Filled.Description
    val Download get() = if (thin) Icons.Outlined.Download else Icons.Filled.Download
    val DriveFileMove get() = if (thin) Icons.Outlined.DriveFileMove else Icons.Filled.DriveFileMove
    val DriveFolderUpload get() = if (thin) Icons.Outlined.DriveFolderUpload else Icons.Filled.DriveFolderUpload
    val Edit get() = if (thin) Icons.Outlined.Edit else Icons.Filled.Edit
    val EnhancedEncryption get() = if (thin) Icons.Outlined.EnhancedEncryption else Icons.Filled.EnhancedEncryption
    val ErrorOutline get() = if (thin) Icons.Outlined.ErrorOutline else Icons.Filled.ErrorOutline
    val Fingerprint get() = if (thin) Icons.Outlined.Fingerprint else Icons.Filled.Fingerprint
    val Folder get() = if (thin) Icons.Outlined.Folder else Icons.Filled.Folder
    val FolderZip get() = if (thin) Icons.Outlined.FolderZip else Icons.Filled.FolderZip
    val GridView get() = if (thin) Icons.Outlined.GridView else Icons.Filled.GridView
    val Image get() = if (thin) Icons.Outlined.Image else Icons.Filled.Image
    val Info get() = if (thin) Icons.Outlined.Info else Icons.Filled.Info
    val InsertDriveFile get() = if (thin) Icons.Outlined.InsertDriveFile else Icons.Filled.InsertDriveFile
    val Key get() = if (thin) Icons.Outlined.Key else Icons.Filled.Key
    val Lock get() = if (thin) Icons.Outlined.Lock else Icons.Filled.Lock
    val Login get() = if (thin) Icons.Outlined.Login else Icons.Filled.Login
    val Logout get() = if (thin) Icons.Outlined.Logout else Icons.Filled.Logout
    val MoreVert get() = if (thin) Icons.Outlined.MoreVert else Icons.Filled.MoreVert
    val Movie get() = if (thin) Icons.Outlined.Movie else Icons.Filled.Movie
    val MusicNote get() = if (thin) Icons.Outlined.MusicNote else Icons.Filled.MusicNote
    val OpenInNew get() = if (thin) Icons.Outlined.OpenInNew else Icons.Filled.OpenInNew
    val Password get() = if (thin) Icons.Outlined.Password else Icons.Filled.Password
    val Pause get() = if (thin) Icons.Outlined.Pause else Icons.Filled.Pause
    val PersonAdd get() = if (thin) Icons.Outlined.PersonAdd else Icons.Filled.PersonAdd
    val PictureAsPdf get() = if (thin) Icons.Outlined.PictureAsPdf else Icons.Filled.PictureAsPdf
    val PieChart get() = if (thin) Icons.Outlined.PieChart else Icons.Filled.PieChart
    val PlayArrow get() = if (thin) Icons.Outlined.PlayArrow else Icons.Filled.PlayArrow
    val Refresh get() = if (thin) Icons.Outlined.Refresh else Icons.Filled.Refresh
    val Science get() = if (thin) Icons.Outlined.Science else Icons.Filled.Science
    val Search get() = if (thin) Icons.Outlined.Search else Icons.Filled.Search
    val SearchOff get() = if (thin) Icons.Outlined.SearchOff else Icons.Filled.SearchOff
    val SelectAll get() = if (thin) Icons.Outlined.SelectAll else Icons.Filled.SelectAll
    val Send get() = if (thin) Icons.Outlined.Send else Icons.Filled.Send
    val Settings get() = if (thin) Icons.Outlined.Settings else Icons.Filled.Settings
    val Share get() = if (thin) Icons.Outlined.Share else Icons.Filled.Share
    val Shield get() = if (thin) Icons.Outlined.Shield else Icons.Filled.Shield
    val Sort get() = if (thin) Icons.Outlined.Sort else Icons.Filled.Sort
    val SwapVert get() = if (thin) Icons.Outlined.SwapVert else Icons.Filled.SwapVert
    val Sync get() = if (thin) Icons.Outlined.Sync else Icons.Filled.Sync
    val Timer get() = if (thin) Icons.Outlined.Timer else Icons.Filled.Timer
    val UploadFile get() = if (thin) Icons.Outlined.UploadFile else Icons.Filled.UploadFile
    val ViewList get() = if (thin) Icons.Outlined.ViewList else Icons.Filled.ViewList
    val ViewModule get() = if (thin) Icons.Outlined.ViewModule else Icons.Filled.ViewModule
    val Visibility get() = if (thin) Icons.Outlined.Visibility else Icons.Filled.Visibility
    val VisibilityOff get() = if (thin) Icons.Outlined.VisibilityOff else Icons.Filled.VisibilityOff
    val Wifi get() = if (thin) Icons.Outlined.Wifi else Icons.Filled.Wifi
}
