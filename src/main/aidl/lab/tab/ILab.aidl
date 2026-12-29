package lab.tab;
import lab.tab.IMeter;
import android.os.ParcelFileDescriptor;
interface ILab {
    String probe() = 0;
    void begin(in ParcelFileDescriptor output, int channel, long deadlineNs, IMeter client) = 1;
    void stop() = 2;
    void destroy() = 16777114;
}
