package net.programmierecke.radiodroid2.alarm

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.TimePicker
import androidx.fragment.app.Fragment
import net.programmierecke.radiodroid2.R
import net.programmierecke.radiodroid2.RadioDroidApp
import java.util.Observer

class FragmentAlarm : Fragment(), TimePickerDialog.OnTimeSetListener {
    lateinit var ram: RadioAlarmManager
        private set
    private lateinit var adapterRadioAlarm: ItemAdapterRadioAlarm
    private lateinit var lvAlarms: ListView
    private var alarmsObserver: Observer? = null
    private var clickedAlarm: DataRadioStationAlarm? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val radioDroidApp = requireActivity().application as RadioDroidApp
        ram = radioDroidApp.alarmManager

        val view = inflater.inflate(R.layout.layout_alarms, container, false)

        adapterRadioAlarm = ItemAdapterRadioAlarm(requireActivity())
        lvAlarms = view.findViewById(R.id.listViewAlarms)
        lvAlarms.adapter = adapterRadioAlarm
        lvAlarms.isClickable = true
        lvAlarms.setOnItemClickListener { parent, _, position, _ ->
            val anObject = parent.getItemAtPosition(position)
            if (anObject is DataRadioStationAlarm) {
                clickOnItem(anObject)
            }
        }

        alarmsObserver = Observer { _, _ -> refreshListAndView() }

        return view
    }

    override fun onResume() {
        super.onResume()

        refreshListAndView()
        alarmsObserver?.let { ram.savedAlarmsObservable.addObserver(it) }
    }

    override fun onPause() {
        super.onPause()

        alarmsObserver?.let { ram.savedAlarmsObservable.deleteObserver(it) }
    }

    private fun refreshListAndView() {
        adapterRadioAlarm.clear()
        adapterRadioAlarm.addAll(*ram.getList())
    }

    private fun clickOnItem(anObject: DataRadioStationAlarm) {
        clickedAlarm = anObject
        val newFragment = TimePickerFragment(anObject.hour, anObject.minute)
        newFragment.setCallback(this)
        newFragment.show(requireActivity().supportFragmentManager, "timePicker")
    }

    override fun onTimeSet(view: TimePicker, hourOfDay: Int, minute: Int) {
        clickedAlarm?.let { alarm ->
            ram.changeTime(alarm.id, hourOfDay, minute)
            view.invalidate()
        }
    }
}
